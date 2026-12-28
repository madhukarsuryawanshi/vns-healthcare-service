package com.vns.healthcare.web;

import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.repository.CustomerRepository;
import com.vns.healthcare.repository.EmployeeRepository;
import com.vns.healthcare.service.DashboardService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.ui.ExtendedModelMap;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardControllerTest {

    @Mock
    private DashboardService dashboardService;
    @Mock
    private EmployeeRepository employeeRepository;
    @Mock
    private CustomerRepository customerRepository;

    @Test
    void home_loadsFiveRecentEmployeesAndPatients() {
        List<Employee> employees = List.of(new Employee(), new Employee());
        List<Customer> customers = List.of(new Customer(), new Customer());
        when(dashboardService.stats()).thenReturn(Map.of("employees", 2L));
        when(employeeRepository.findTop5ByOrderByCreatedAtDesc()).thenReturn(employees);
        when(customerRepository.findTop5WithEmployee(PageRequest.of(0, 5))).thenReturn(customers);

        ExtendedModelMap model = new ExtendedModelMap();
        String view = new DashboardController(dashboardService, employeeRepository, customerRepository).home(model);

        assertEquals("dashboard", view);
        assertEquals(employees, model.getAttribute("recentEmployees"));
        assertEquals(customers, model.getAttribute("recentCustomers"));
        verify(customerRepository).findTop5WithEmployee(PageRequest.of(0, 5));
    }
}
