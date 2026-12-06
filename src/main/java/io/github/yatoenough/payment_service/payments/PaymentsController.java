package io.github.yatoenough.payment_service.payments;

import io.github.yatoenough.payment_service.payments.dto.CreatePaymentDto;
import io.github.yatoenough.payment_service.payments.dto.PaymentDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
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

    @GetMapping("/{id}")
    public ResponseEntity<PaymentDto> getPayment(@PathVariable UUID id) {
        Payment payment = paymentsService.getPaymentById(id);

        PaymentDto response = PaymentDto.from(payment);
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<PaymentDto> createPayment(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 255) String idempotencyKey,
            @Valid @RequestBody CreatePaymentDto dto) {
        CreatePaymentResult result = paymentsService.createPayment(idempotencyKey, dto);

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
