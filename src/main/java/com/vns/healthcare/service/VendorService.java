package com.vns.healthcare.service;

import com.vns.healthcare.entity.Vendor;
import com.vns.healthcare.repository.VendorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Service
public class VendorService {

    private final VendorRepository vendorRepository;

    public VendorService(VendorRepository vendorRepository) {
        this.vendorRepository = vendorRepository;
    }

    @Transactional
    public Vendor create(String vendorName, String emailId, String address, String mobileNo, MultipartFile document) throws IOException {
        validateVendorDetails(vendorName, emailId, address, mobileNo);
        Vendor vendor = new Vendor();
        vendor.setVendorName(vendorName.trim());
        vendor.setEmailId(blankToNull(emailId));
        vendor.setAddress(blankToNull(address));
        vendor.setMobileNo(blankToNull(mobileNo));
        if (document != null && !document.isEmpty()) {
            vendor.setDocumentFilename(document.getOriginalFilename());
            vendor.setDocumentContentType(document.getContentType());
            vendor.setDocumentData(document.getBytes());
        }
        return vendorRepository.save(vendor);
    }

    @Transactional
    public Vendor update(Long id, String vendorName, String emailId, String address, String mobileNo, MultipartFile document) throws IOException {
        Vendor vendor = vendorRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vendor not found."));
        validateVendorDetails(vendorName, emailId, address, mobileNo);
        vendor.setVendorName(vendorName.trim());
        vendor.setEmailId(blankToNull(emailId));
        vendor.setAddress(blankToNull(address));
        vendor.setMobileNo(blankToNull(mobileNo));
        if (document != null && !document.isEmpty()) {
            vendor.setDocumentFilename(document.getOriginalFilename());
            vendor.setDocumentContentType(document.getContentType());
            vendor.setDocumentData(document.getBytes());
        }
        return vendorRepository.save(vendor);
    }

    private void validateVendorDetails(String vendorName, String emailId, String address, String mobileNo) {
        if (vendorName == null || vendorName.trim().isEmpty()) {
            throw new IllegalArgumentException("Vendor name is required.");
        }
        if (emailId == null || emailId.trim().isEmpty()) {
            throw new IllegalArgumentException("Email ID is required.");
        }
        if (!emailId.trim().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Enter a valid email ID.");
        }
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("Address is required.");
        }
        if (mobileNo == null || !mobileNo.trim().matches("[0-9]{10}")) {
            throw new IllegalArgumentException("Enter a valid 10-digit mobile number.");
        }
    }

    @Transactional
    public void delete(Long id) {
        Vendor vendor = vendorRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Vendor not found."));
        vendorRepository.delete(vendor);
    }

    private String blankToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}
