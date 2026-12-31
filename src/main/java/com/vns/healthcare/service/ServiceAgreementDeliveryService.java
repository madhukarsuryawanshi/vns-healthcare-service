package com.vns.healthcare.service;

import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerDocument;
import com.vns.healthcare.entity.ServiceAgreementSigningToken;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.repository.ServiceAgreementSigningTokenRepository;
import com.vns.healthcare.security.EmailService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

@Service
public class ServiceAgreementDeliveryService {

    private final ServiceAgreementSigningTokenRepository tokenRepository;
    private final EmailService emailService;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;
    @Value("${app.whatsapp.enabled:false}")
    private boolean whatsappEnabled;
    @Value("${app.whatsapp.api-url:https://graph.facebook.com}")
    private String whatsappApiUrl;
    @Value("${app.whatsapp.api-version:v18.0}")
    private String whatsappApiVersion;
    @Value("${app.whatsapp.token:}")
    private String whatsappToken;
    @Value("${app.whatsapp.phone-number-id:}")
    private String whatsappPhoneNumberId;

    public ServiceAgreementDeliveryService(ServiceAgreementSigningTokenRepository tokenRepository,
                                           EmailService emailService) {
        this.tokenRepository = tokenRepository;
        this.emailService = emailService;
    }

    @Transactional
    public void send(Customer customer, CustomerDocument document) {
        ServiceAgreementSigningToken signingToken = new ServiceAgreementSigningToken();
        signingToken.setToken(generateToken());
        signingToken.setCustomer(customer);
        signingToken.setDocument(document);
        signingToken.setCreatedAt(LocalDateTime.now());
        signingToken.setExpiresAt(LocalDateTime.now().plusDays(7));
        signingToken = tokenRepository.save(signingToken);

        String signingUrl = baseUrl.replaceAll("/$", "")
                + "/agreement/sign?token=" + signingToken.getToken();
        String message = "VNS Healthcare service agreement is ready for your signature.\n"
                + "Complete it securely here: " + signingUrl
                + "\nThis link expires in 7 days.";

        if (customer.getEmail() != null && !customer.getEmail().trim().isEmpty()) {
            boolean emailSent = emailService.sendAttachments(
                    List.of(customer.getEmail().trim()),
                    "VNS Healthcare - Service Agreement for Signature",
                    message,
                    List.of(new EmailService.Attachment(document.getOriginalFilename(),
                            document.getFileData(), "application/pdf")));
            if (emailSent) signingToken.setEmailSentAt(LocalDateTime.now());
        }

        if (whatsappEnabled && customer.getMobileNo() != null
                && !customer.getMobileNo().trim().isEmpty()) {
            if (sendWhatsApp(customer.getMobileNo().trim(), message)) {
                signingToken.setWhatsappSentAt(LocalDateTime.now());
            }
        }
        tokenRepository.save(signingToken);

        if (signingToken.getEmailSentAt() == null
                && signingToken.getWhatsappSentAt() == null) {
            throw new BusinessException("Unable to send the service agreement by email or WhatsApp");
        }
    }

    @Transactional
    public void markUsed(ServiceAgreementSigningToken signingToken) {
        signingToken.setUsedAt(LocalDateTime.now());
        tokenRepository.save(signingToken);
    }

    public ServiceAgreementSigningToken validate(String token) {
        if (token == null || token.trim().isEmpty()) {
            throw new BusinessException("Signing link is missing");
        }
        ServiceAgreementSigningToken signingToken = tokenRepository.findByToken(token.trim())
                .orElseThrow(() -> new BusinessException("Invalid signing link"));
        if (signingToken.getUsedAt() != null) {
            throw new BusinessException("This service agreement has already been signed");
        }
        if (signingToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessException("This signing link has expired");
        }
        return signingToken;
    }

    private String generateToken() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private boolean sendWhatsApp(String mobile, String message) {
        if (whatsappToken.isBlank() || whatsappPhoneNumberId.isBlank()) {
            return false;
        }
        String normalized = mobile.replaceAll("[^0-9]", "");
        if (normalized.startsWith("0")) normalized = normalized.substring(1);
        if (!normalized.startsWith("91") && normalized.length() == 10) normalized = "91" + normalized;

        String payload = "{\"messaging_product\":\"whatsapp\",\"to\":\""
                + normalized.replace("\\", "\\\\").replace("\"", "\\\"")
                + "\",\"type\":\"text\",\"text\":{\"body\":"
                + quoteJson(message) + "}}";
        try {
            URI uri = URI.create(whatsappApiUrl.replaceAll("/$", "") + "/"
                    + whatsappApiVersion + "/" + whatsappPhoneNumberId + "/messages");
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer " + whatsappToken)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = HttpClient.newHttpClient()
                    .send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() >= 200 && response.statusCode() < 300;
        } catch (Exception ex) {
            return false;
        }
    }

    private String quoteJson(String value) {
        return "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n") + "\"";
    }
}
