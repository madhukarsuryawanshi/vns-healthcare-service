package com.vns.healthcare.web;

import com.vns.healthcare.entity.Vendor;
import com.vns.healthcare.repository.VendorRepository;
import com.vns.healthcare.service.VendorService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.ui.Model;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

@Controller
@RequestMapping("/vendors")
public class VendorController {

    private final VendorService vendorService;
    private final VendorRepository vendorRepository;

    public VendorController(VendorService vendorService, VendorRepository vendorRepository) {
        this.vendorService = vendorService;
        this.vendorRepository = vendorRepository;
    }

    @PreAuthorize("hasAuthority('customers:read') or hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping
    public String list(org.springframework.ui.Model model) {
        model.addAttribute("page", "customers");
        model.addAttribute("vendors", vendorRepository.findAll());
        return "vendors/list";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("page", "customers");
        return "vendors/form";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping
    public Object create(@RequestParam String vendorName,
                         @RequestParam(required = false) String emailId,
                         @RequestParam(required = false) String address,
                         @RequestParam(required = false) String mobileNo,
                         @RequestParam(required = false) MultipartFile document,
                         RedirectAttributes redirectAttributes,
                         HttpServletRequest request) {
        boolean ajax = "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))
                || (request.getHeader("Accept") != null && request.getHeader("Accept").contains("application/json"));
        try {
            Vendor vendor = vendorService.create(vendorName, emailId, address, mobileNo, document);
            redirectAttributes.addFlashAttribute("success", "Vendor created successfully.");
            if (ajax) {
                return ResponseEntity.ok(Map.of("success", true, "message", "Vendor created successfully.", "vendorId", vendor.getId()));
            }
            return "redirect:/vendors";
        } catch (Exception ex) {
            if (ajax) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", ex.getMessage()));
            }
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/vendors/new";
        }
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        Vendor vendor = vendorRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vendor not found"));
        model.addAttribute("page", "customers");
        model.addAttribute("vendor", vendor);
        return "vendors/edit";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id}/edit")
    public String update(@PathVariable Long id,
                         @RequestParam String vendorName,
                         @RequestParam(required = false) String emailId,
                         @RequestParam(required = false) String address,
                         @RequestParam(required = false) String mobileNo,
                         @RequestParam(required = false) MultipartFile document,
                         RedirectAttributes redirectAttributes) {
        try {
            vendorService.update(id, vendorName, emailId, address, mobileNo, document);
            redirectAttributes.addFlashAttribute("success", "Vendor updated successfully.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/vendors/" + id + "/edit";
        }
        return "redirect:/vendors";
    }

    @PreAuthorize("hasAuthority('customers:write') or hasRole('ADMIN')")
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            vendorService.delete(id);
            redirectAttributes.addFlashAttribute("success", "Vendor deleted successfully.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/vendors";
    }

    @PreAuthorize("hasAuthority('customers:read') or hasAuthority('customers:write') or hasRole('ADMIN')")
    @GetMapping("/{id}/document")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable Long id) {
        Vendor vendor = vendorRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Vendor not found"));
        if (vendor.getDocumentData() == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + vendor.getDocumentFilename())
                .contentType(MediaType.parseMediaType(vendor.getDocumentContentType() == null ? "application/octet-stream" : vendor.getDocumentContentType()))
                .body(vendor.getDocumentData());
    }
}
