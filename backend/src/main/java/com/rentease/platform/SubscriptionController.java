package com.rentease.platform;

import com.rentease.contract.ContractService;
import com.rentease.contract.ContractService.ContractResponse;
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
import java.util.List;
import java.util.Map;

/** The building owner's subscription page: status, contract, payment history and payment upload. */
@RestController
@RequestMapping("/api/v1/subscription")
@PreAuthorize("hasRole('OWNER')")
public class SubscriptionController {

    private final SubscriptionService service;
    private final ContractService contracts;

    public SubscriptionController(SubscriptionService service, ContractService contracts) {
        this.service = service;
        this.contracts = contracts;
    }

    @GetMapping
    public SubscriptionOverview overview() {
        return service.overview(CurrentUser.orgId());
    }

    @GetMapping("/quote")
    public Map<String, Object> quote(@RequestParam(defaultValue = "SUBSCRIPTION") SubscriptionPaymentKind kind,
                                     @RequestParam(required = false) Integer months,
                                     @RequestParam(required = false) Integer extraBuildings) {
        return service.quote(CurrentUser.orgId(), kind, months, extraBuildings);
    }

    /** The owner's contracts with the system owner (newest first), for viewing and printing. */
    @GetMapping("/contracts")
    public List<ContractResponse> contracts() {
        return contracts.list(CurrentUser.orgId());
    }

    @PostMapping(value = "/payments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse submit(@RequestParam(defaultValue = "SUBSCRIPTION") SubscriptionPaymentKind kind,
                                  @RequestParam(required = false) Integer months,
                                  @RequestParam(required = false) Integer extraBuildings,
                                  @RequestParam String transactionId,
                                  @RequestParam String paymentMethod,
                                  @RequestParam(required = false) String payerName,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paymentDate,
                                  @RequestParam(required = false) String note,
                                  @RequestPart("receipt") MultipartFile receipt) {
        var cmd = new SubmitPaymentCommand(kind, months, extraBuildings, transactionId, paymentMethod, payerName, paymentDate, note);
        return PaymentResponse.from(service.submit(CurrentUser.orgId(), cmd, receipt));
    }
}
