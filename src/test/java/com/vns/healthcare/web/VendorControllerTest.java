package com.vns.healthcare.web;

import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerDuty;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.entity.Vendor;
import com.vns.healthcare.repository.BusinessBankAccountRepository;
import com.vns.healthcare.repository.CustomerRepository;
import com.vns.healthcare.repository.VendorRepository;
import com.vns.healthcare.service.CustomerDutyService;
import com.vns.healthcare.service.VendorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VendorControllerTest {

    @Mock
    private VendorService vendorService;
    @Mock
    private VendorRepository vendorRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private CustomerDutyService customerDutyService;
    @Mock
    private BusinessBankAccountRepository businessBankAccountRepository;

    @Test
    void profile_exposesSelectedMonthDutyRosterForInvoiceAttachment() {
        Vendor vendor = new Vendor();
        vendor.setId(8L);
        vendor.setVendorName("Care Vendor");
        Customer patient = new Customer();
        patient.setId(21L);
        patient.setPatientName("Anita Sharma");
        patient.setCharges(new BigDecimal("100"));
        Customer secondPatient = new Customer();
        secondPatient.setId(22L);
        secondPatient.setPatientName("Ramesh Patil");
        secondPatient.setCharges(new BigDecimal("120"));

        Employee employee = new Employee();
        employee.setFullName("Bablu Chauhan");
        CustomerDuty assigned = duty(LocalDate.of(2026, 10, 1), employee, false);
        CustomerDuty hold = duty(LocalDate.of(2026, 10, 2), null, true);

        when(vendorRepository.findById(8L)).thenReturn(Optional.of(vendor));
        when(customerRepository.findByVendorId(8L)).thenReturn(List.of(patient, secondPatient));
        when(customerDutyService.list(21L, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
                .thenReturn(List.of(assigned, hold));
        when(customerDutyService.list(22L, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
                .thenReturn(List.of());
        when(businessBankAccountRepository.findAll()).thenReturn(List.of());

        ExtendedModelMap model = new ExtendedModelMap();
        String view = new VendorController(vendorService, vendorRepository, customerRepository,
                customerDutyService, businessBankAccountRepository).profile(8L, "2026-10", model);

        assertEquals("vendors/profile", view);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rosterGroups = (List<Map<String, Object>>) model.getAttribute("rosterGroups");
        assertEquals(2, rosterGroups.size());
        assertEquals("Anita Sharma", rosterGroups.get(0).get("patientName"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> patientRoster = (List<Map<String, Object>>) rosterGroups.get(0).get("days");
        assertEquals(31, patientRoster.size());
        assertEquals(Map.of("date", "01 Oct 2026", "day", "Thursday", "assignment", "Bablu Chauhan", "hold", false),
                patientRoster.get(0));
        assertEquals("Hold", patientRoster.get(1).get("assignment"));
        assertEquals(true, patientRoster.get(1).get("hold"));
        assertEquals("Unassigned", patientRoster.get(2).get("assignment"));
        assertEquals("Ramesh Patil", rosterGroups.get(1).get("patientName"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> secondPatientRoster = (List<Map<String, Object>>) rosterGroups.get(1).get("days");
        assertEquals(31, secondPatientRoster.size());
    }

    private CustomerDuty duty(LocalDate date, Employee employee, boolean hold) {
        CustomerDuty duty = new CustomerDuty();
        duty.setDutyDate(date);
        duty.setEmployee(employee);
        duty.setHold(hold);
        return duty;
    }
}
