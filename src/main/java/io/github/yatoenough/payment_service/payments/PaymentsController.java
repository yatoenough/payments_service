package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;
import io.github.yatoenough.payment_service.payments.dto.PaymentDto;
import io.github.yatoenough.payment_service.payments.dto.PageResponse;
import io.github.yatoenough.payment_service.payments.validation.Iso4217Currency;
import io.github.yatoenough.payment_service.security.AuthenticatedClient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/payments")
public class PaymentsController {

    private final PaymentsService paymentsService;

    public PaymentsController(PaymentsService paymentsService) {
        this.paymentsService = paymentsService;
    }

    @GetMapping
    public PageResponse<PaymentDto> listPayments(
            @AuthenticationPrincipal AuthenticatedClient client,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) @Iso4217Currency String currency,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(paymentsService.listPayments(client.id(), status, currency, pageable), PaymentDto::from);
    }

    @GetMapping("/{id}")
    public ResponseEntity<PaymentDto> getPayment(@AuthenticationPrincipal AuthenticatedClient client,
                                                 @PathVariable UUID id) {
        Payment payment = paymentsService.getPaymentById(client.id(), id);

        PaymentDto response = PaymentDto.from(payment);
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<PaymentDto> createPayment(
            @AuthenticationPrincipal AuthenticatedClient client,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 255) String idempotencyKey,
            @Valid @RequestBody CreatePaymentDto dto) {
        CreatePaymentResult result = paymentsService.createPayment(client.id(), idempotencyKey, dto);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(result.payment().id())
                .toUri();

        ResponseEntity.BodyBuilder response = ResponseEntity.status(result.status()).location(location);
        if (result.replayed()) {
            response.header("Idempotent-Replayed", "true");
        }
        return response.body(result.payment());
    }

}
