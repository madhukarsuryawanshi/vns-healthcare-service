package com.vns.healthcare.service;

import com.vns.healthcare.domain.CustomerStatus;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.repository.CustomerDocumentRepository;
import com.vns.healthcare.repository.CustomerRepository;
import com.vns.healthcare.repository.VendorRepository;
import com.vns.healthcare.web.CustomerForm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private CustomerDocumentRepository documentRepository;

    @Mock
    private EmployeeService employeeService;

    @Mock
    private CodeGeneratorService codeGeneratorService;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private VendorRepository vendorRepository;

    @Mock
    private CustomerServiceAgreementPdfService serviceAgreementPdfService;

    @InjectMocks
    private CustomerService customerService;

    @BeforeEach
    void setUpAgreementStorage() throws java.io.IOException {
        lenient().when(serviceAgreementPdfService.generate(any(Customer.class)))
                .thenReturn(new byte[]{1, 2, 3});
        lenient().when(fileStorageService.storeCustomer(any(), anyString(), any(byte[].class)))
                .thenReturn("stored-agreement.pdf");
    }

    @Test
    void create_usesPatientNameAsCustomerIdentity() {
        CustomerForm form = new CustomerForm();
        form.setPatientName("Sarla Malhotra");
        form.setMobileNo("9876543210");
        form.setAddress("Bengaluru");
        form.setAge(52);
        form.setServiceStartDate(LocalDate.of(2026, 9, 1));
        form.setServiceType("HOURS_24");
        form.setCharges(BigDecimal.valueOf(25000));
        form.setAdvancePayment(BigDecimal.ZERO);

        when(codeGeneratorService.nextCustomerCode()).thenReturn("CUS-1001");
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> savedCustomer(invocation.getArgument(0)));

        Customer saved = customerService.create(form);

        assertEquals("CUS-1001", saved.getCustCode());
        assertEquals("Sarla Malhotra", saved.getPatientName());
        org.mockito.ArgumentCaptor<com.vns.healthcare.entity.CustomerDocument> documentCaptor =
                org.mockito.ArgumentCaptor.forClass(com.vns.healthcare.entity.CustomerDocument.class);
        org.mockito.Mockito.verify(documentRepository).save(documentCaptor.capture());
        assertEquals("Service Agreement - CUS-1001.pdf", documentCaptor.getValue().getOriginalFilename());
        assertEquals("application/pdf", documentCaptor.getValue().getContentType());
        assertArrayEquals(new byte[]{1, 2, 3}, documentCaptor.getValue().getFileData());
    }

    @Test
    void delete_archivesCustomerAndPreservesRelatedRecords() {
        Customer customer = new Customer();
        customer.setId(109L);
        customer.setPatientName("Archived patient");
        when(customerRepository.findWithEmployee(109L)).thenReturn(java.util.Optional.of(customer));
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        customerService.delete(109L);

        assertTrue(customer.isArchived());
        verify(customerRepository).save(customer);
        verify(customerRepository, never()).delete(any(Customer.class));
    }

    @Test
    void create_persistsServiceStartDateAndCharges() {
        CustomerForm form = new CustomerForm();
        form.setPatientName("Malti Pande");
        form.setMobileNo("9876543211");
        form.setAddress("Pune");
        form.setAge(60);
        form.setServiceStartDate(LocalDate.of(2026, 11, 26));
        form.setServiceType("HOURS_24");
        form.setCharges(new BigDecimal("1000.00"));
        form.setAdvancePayment(BigDecimal.ZERO);

        when(codeGeneratorService.nextCustomerCode()).thenReturn("CUS-1002");
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> savedCustomer(invocation.getArgument(0)));

        Customer saved = customerService.create(form);

        assertEquals(LocalDate.of(2026, 11, 26), saved.getServiceStartDate());
        assertEquals(new BigDecimal("1000.00"), saved.getCharges());
    }

    @Test
    void create_persistsVendorCustomerTypeAndVendorRelation() {
        com.vns.healthcare.entity.Vendor vendor = new com.vns.healthcare.entity.Vendor();
        vendor.setId(20L);
        vendor.setVendorName("ABC Vendor");

        CustomerForm form = new CustomerForm();
        form.setPatientName("Vendor Patient");
        form.setMobileNo("9876543210");
        form.setAddress("Pune");
        form.setAge(40);
        form.setServiceStartDate(LocalDate.of(2026, 12, 14));
        form.setServiceType("HOURS_24");
        form.setCharges(new BigDecimal("1000.00"));
        form.setAdvancePayment(BigDecimal.ZERO);
        form.setCustomerType("VENDOR");
        form.setVendorId(20L);

        when(codeGeneratorService.nextCustomerCode()).thenReturn("CUS-1003");
        when(vendorRepository.findById(20L)).thenReturn(java.util.Optional.of(vendor));
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> savedCustomer(invocation.getArgument(0)));

        Customer saved = customerService.create(form);

        assertEquals("VENDOR", saved.getCustomerType());
        assertEquals("ABC Vendor", saved.getVendor().getVendorName());
    }

    @Test
    void assignEmployee_releasesAssignmentWhenUnassigned() {
        Employee employee = new Employee();
        employee.setId(7L);
        employee.setFullName("Madhukar");

        Customer customer = new Customer();
        customer.setId(5L);
        customer.setStatus(CustomerStatus.ASSIGNED);
        customer.setAssignedEmployee(employee);

        when(customerRepository.findWithEmployee(5L)).thenReturn(java.util.Optional.of(customer));

        customerService.assignEmployee(5L, null);

        assertNull(customer.getAssignedEmployee());
        assertEquals(CustomerStatus.NEW, customer.getStatus());
    }

    @Test
    void closeService_usesSelectedCloseDateAndReleasesEmployee() {
        Customer customer = new Customer();
        customer.setId(15L);
        customer.setStatus(CustomerStatus.ASSIGNED);
        customer.setServiceStartDate(LocalDate.of(2026, 11, 1));
        customer.setAssignedEmployee(new Employee());

        CustomerDutyService dutyServiceMock = org.mockito.Mockito.mock(CustomerDutyService.class);
        org.mockito.Mockito.when(dutyServiceMock.calculateCharges(any(Customer.class), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(BigDecimal.valueOf(3000.00));
        when(customerRepository.findWithEmployee(15L)).thenReturn(java.util.Optional.of(customer));
        when(customerRepository.save(customer)).thenReturn(customer);

        Customer closed = customerService.closeService(15L, LocalDate.of(2026, 11, 27), dutyServiceMock);

        assertEquals(CustomerStatus.CLOSED, closed.getStatus());
        assertEquals(LocalDate.of(2026, 11, 27), closed.getServiceClosedDate());
        assertNull(closed.getAssignedEmployee());
        assertEquals(BigDecimal.valueOf(3000.00), closed.getBilledAmount());
        org.mockito.Mockito.verify(dutyServiceMock)
                .clearAfterCloseDate(customer, LocalDate.of(2026, 11, 27));
    }

    @Test
    void closeService_detachesEmployeeWithoutKnownLanguagesLazyLoad() {
        Customer customer = new Customer();
        customer.setId(15L);
        customer.setStatus(CustomerStatus.ASSIGNED);
        customer.setServiceStartDate(LocalDate.of(2026, 11, 1));
        Employee employee = new Employee();
        employee.setId(9L);
        employee.setFullName("Harish");
        customer.setAssignedEmployee(employee);

        CustomerDutyService dutyServiceMock = org.mockito.Mockito.mock(CustomerDutyService.class);
        org.mockito.Mockito.when(dutyServiceMock.calculateCharges(any(Customer.class), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(BigDecimal.valueOf(1000.00));
        when(customerRepository.findWithEmployee(15L)).thenReturn(java.util.Optional.of(customer));
        when(customerRepository.save(customer)).thenReturn(customer);

        Customer closed = customerService.closeService(15L, LocalDate.of(2026, 11, 27), dutyServiceMock);

        assertEquals(CustomerStatus.CLOSED, closed.getStatus());
        assertNull(closed.getAssignedEmployee());
    }

    @Test
    void closeService_clearsAssignedEmployeeAndMarksCustomerClosed() {
        Employee employee = new Employee();
        employee.setId(9L);
        employee.setFullName("Harish");

        Customer customer = new Customer();
        customer.setId(15L);
        customer.setStatus(CustomerStatus.ASSIGNED);
        customer.setAssignedEmployee(employee);
        customer.setCharges(BigDecimal.valueOf(20000));

        CustomerDutyService dutyService = new CustomerDutyService(null, null, null, null);
        // use a mock from Mockito instead of a real instance with null dependencies
        CustomerDutyService dutyServiceMock = org.mockito.Mockito.mock(CustomerDutyService.class);
        org.mockito.Mockito.when(dutyServiceMock.calculateCharges(any(Customer.class), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(BigDecimal.valueOf(1500.00));

        when(customerRepository.findWithEmployee(15L)).thenReturn(java.util.Optional.of(customer));
        when(customerRepository.save(customer)).thenReturn(customer);

        Customer closed = customerService.closeService(15L, dutyServiceMock);

        assertEquals(CustomerStatus.CLOSED, closed.getStatus());
        assertNull(closed.getAssignedEmployee());
        assertEquals(BigDecimal.valueOf(1500.00), closed.getBilledAmount());
        assertEquals(LocalDate.now(), closed.getServiceClosedDate());
    }

    private Customer savedCustomer(Customer customer) {
        if (customer.getId() == null) {
            customer.setId(100L);
        }
        return customer;
    }
}
