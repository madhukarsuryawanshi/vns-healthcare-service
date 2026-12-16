package com.vns.healthcare.service;

import com.vns.healthcare.entity.Vendor;
import com.vns.healthcare.repository.VendorRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VendorServiceTest {

    @Mock
    private VendorRepository vendorRepository;

    @InjectMocks
    private VendorService vendorService;

    @Test
    void create_savesVendorWithDocument() throws Exception {
        MockMultipartFile document = new MockMultipartFile(
                "document", "vendor.pdf", "application/pdf", "pdf-data".getBytes());
        when(vendorRepository.save(any(Vendor.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Vendor vendor = vendorService.create("ABC Vendor", "vendor@example.com", "Pune", "9876543210", document);

        assertEquals("ABC Vendor", vendor.getVendorName());
        assertEquals("vendor@example.com", vendor.getEmailId());
        assertEquals("9876543210", vendor.getMobileNo());
        assertEquals("vendor.pdf", vendor.getDocumentFilename());
    }

    @Test
    void create_requiresVendorName() {
        assertThrows(IllegalArgumentException.class,
                () -> vendorService.create("  ", null, null, null, null));
    }

    @Test
    void create_requiresEmailAddressAndMobile() {
        assertEquals("Email ID is required.", assertThrows(IllegalArgumentException.class,
                () -> vendorService.create("ABC Vendor", " ", "Pune", "9876543210", null)).getMessage());
        assertEquals("Address is required.", assertThrows(IllegalArgumentException.class,
                () -> vendorService.create("ABC Vendor", "vendor@example.com", " ", "9876543210", null)).getMessage());
        assertEquals("Enter a valid 10-digit mobile number.", assertThrows(IllegalArgumentException.class,
                () -> vendorService.create("ABC Vendor", "vendor@example.com", "Pune", "123", null)).getMessage());
    }

    @Test
    void create_rejectsInvalidEmail() {
        assertEquals("Enter a valid email ID.", assertThrows(IllegalArgumentException.class,
                () -> vendorService.create("ABC Vendor", "invalid-email", "Pune", "9876543210", null)).getMessage());
    }

    @Test
    void update_changesVendorFieldsAndPreservesExistingDocumentWhenNoNewFile() throws Exception {
        Vendor vendor = new Vendor();
        vendor.setVendorName("Old Vendor");
        vendor.setDocumentFilename("old.pdf");
        vendor.setDocumentData("old".getBytes());
        when(vendorRepository.findById(7L)).thenReturn(Optional.of(vendor));
        when(vendorRepository.save(any(Vendor.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Vendor updated = vendorService.update(7L, "New Vendor", "new@example.com", "Mumbai", "9999999999", null);

        assertEquals("New Vendor", updated.getVendorName());
        assertEquals("old.pdf", updated.getDocumentFilename());
        assertEquals("9999999999", updated.getMobileNo());
    }

    @Test
    void delete_removesVendor() {
        Vendor vendor = new Vendor();
        vendor.setId(7L);
        when(vendorRepository.findById(7L)).thenReturn(Optional.of(vendor));

        vendorService.delete(7L);

        verify(vendorRepository).delete(vendor);
    }
}
