package com.rentease.platform;

import com.rentease.platform.SubscriptionDtos.PaymentResponse;
import com.rentease.platform.SubscriptionDtos.SubscriptionOverview;
import com.rentease.platform.SubscriptionService.SubmitPaymentCommand;
import com.rentease.security.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.UUID;

/** The building owner's subscription page: status, plans, payment history and payment upload. */
@RestController
@RequestMapping("/api/v1/subscription")
@PreAuthorize("hasRole('OWNER')")
public class SubscriptionController {

    private final SubscriptionService service;

    public SubscriptionController(SubscriptionService service) {
        this.service = service;
    }

    @GetMapping
    public SubscriptionOverview overview() {
        return service.overview(CurrentUser.orgId());
    }

    @PostMapping(value = "/payments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse submit(@RequestParam UUID planId,
                                  @RequestParam int months,
                                  @RequestParam String transactionId,
                                  @RequestParam String paymentMethod,
                                  @RequestParam(required = false) String payerName,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paymentDate,
                                  @RequestParam(required = false) String note,
                                  @RequestPart("receipt") MultipartFile receipt) {
        var cmd = new SubmitPaymentCommand(planId, months, transactionId, paymentMethod, payerName, paymentDate, note);
        return PaymentResponse.from(service.submit(CurrentUser.orgId(), cmd, receipt));
    }
}
