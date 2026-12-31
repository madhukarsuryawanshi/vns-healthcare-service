package com.vns.healthcare.web;

import com.vns.healthcare.entity.ServiceAgreementSigningToken;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.service.CustomerService;
import com.vns.healthcare.service.ServiceAgreementDeliveryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;

@Controller
@RequestMapping("/agreement")
public class ServiceAgreementSigningController {

    private final ServiceAgreementDeliveryService deliveryService;
    private final CustomerService customerService;

    public ServiceAgreementSigningController(ServiceAgreementDeliveryService deliveryService,
                                             CustomerService customerService) {
        this.deliveryService = deliveryService;
        this.customerService = customerService;
    }

    @GetMapping("/sign")
    public String signPage(@RequestParam("token") String token, Model model) {
        try {
            ServiceAgreementSigningToken signingToken = deliveryService.validate(token);
            model.addAttribute("token", signingToken.getToken());
            model.addAttribute("patientName", signingToken.getCustomer().getPatientName());
            model.addAttribute("signedAt", LocalDateTime.now());
            return "agreement/sign";
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            return "agreement/sign-error";
        }
    }

    @PostMapping("/sign")
    public String submitSignature(@RequestParam("token") String token,
                                  @RequestParam("representativeName") String representativeName,
                                  @RequestParam("relationship") String relationship,
                                  @RequestParam("place") String place,
                                  @RequestParam("signature") String signature,
                                  Model model) {
        try {
            ServiceAgreementSigningToken signingToken = deliveryService.validate(token);
            customerService.signServiceAgreement(
                    signingToken.getCustomer().getId(),
                    signingToken.getDocument().getId(),
                    representativeName, relationship, place, signature);
            signingToken.setUsedAt(LocalDateTime.now());
            deliveryService.markUsed(signingToken);
            model.addAttribute("patientName", signingToken.getCustomer().getPatientName());
            return "agreement/sign-success";
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            return "agreement/sign-error";
        }
    }
}
