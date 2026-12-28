package com.vns.healthcare.service;

import com.vns.healthcare.config.CacheRefreshService;
import com.vns.healthcare.domain.CustomerStatus;
import com.vns.healthcare.domain.EmployeeStatus;
import com.vns.healthcare.domain.Gender;
import com.vns.healthcare.domain.TrainingStatus;
import com.vns.healthcare.entity.Attendance;
import com.vns.healthcare.entity.Customer;
import com.vns.healthcare.entity.CustomerDuty;
import com.vns.healthcare.entity.Employee;
import com.vns.healthcare.entity.EmployeeDocument;
import com.vns.healthcare.entity.SalaryPayment;
import com.vns.healthcare.exception.BusinessException;
import com.vns.healthcare.repository.AttendanceRepository;
import com.vns.healthcare.repository.CustomerDutyRepository;
import com.vns.healthcare.repository.CustomerRepository;
import com.vns.healthcare.repository.EmployeeDocumentRepository;
import com.vns.healthcare.repository.EmployeeRepository;
import com.vns.healthcare.repository.SalaryPaymentRepository;
import com.vns.healthcare.web.EmployeeForm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class EmployeeService {

    private static final Logger log = LoggerFactory.getLogger(EmployeeService.class);

    private final EmployeeRepository employeeRepository;
    private final EmployeeDocumentRepository documentRepository;
    private final AttendanceRepository attendanceRepository;
    private final SalaryPaymentRepository salaryPaymentRepository;
    private final CustomerDutyRepository customerDutyRepository;
    private final CustomerRepository customerRepository;
    private final CodeGeneratorService codeGeneratorService;
    private final FileStorageService fileStorageService;
    private final CacheManager cacheManager;
    private final CacheRefreshService cacheRefreshService;

    public EmployeeService(EmployeeRepository employeeRepository,
                           EmployeeDocumentRepository documentRepository,
                           AttendanceRepository attendanceRepository,
                           SalaryPaymentRepository salaryPaymentRepository,
                           CustomerDutyRepository customerDutyRepository,
                           CustomerRepository customerRepository,
                           CodeGeneratorService codeGeneratorService,
                           FileStorageService fileStorageService,
                           CacheManager cacheManager,
                           CacheRefreshService cacheRefreshService) {
        this.employeeRepository = employeeRepository;
        this.documentRepository = documentRepository;
        this.attendanceRepository = attendanceRepository;
        this.salaryPaymentRepository = salaryPaymentRepository;
        this.customerDutyRepository = customerDutyRepository;
        this.customerRepository = customerRepository;
        this.codeGeneratorService = codeGeneratorService;
        this.fileStorageService = fileStorageService;
        this.cacheManager = cacheManager;
        this.cacheRefreshService = cacheRefreshService;
    }

    @Transactional(readOnly = true)
    public List<Employee> list(String query) {
        String search = query == null ? "" : query.trim();
        String cacheKey = search.isEmpty() ? "all" : search;
        Cache cache = cache("employee-lists");
        if (cache != null) {
            List<Employee> cached = cache.get(cacheKey, List.class);
            if (cached != null) {
                log.info("CACHE HIT employee-lists key=[{}] records={}", cacheKey, cached.size());
                return cached;
            }
        }
        log.info("CACHE MISS employee-lists key=[{}] -> querying DB", cacheKey);
        List<Employee> result;
        if (search.isEmpty()) {
            result = employeeRepository.findTop5ByOrderByCreatedAtDesc();
        } else {
            String prefix = EmployeeRepository.buildPrefix(search);
            result = employeeRepository.findSuggestions(prefix, PageRequest.of(0, 20));
        }
        if (cache != null) {
            cache.put(cacheKey, detachEmployeeListForCache(result));
        }
        log.info("LOADED {} employee records into employee-lists cache key=[{}]", result.size(), cacheKey);
        return result;
    }

    @Transactional(readOnly = true)
    public Page<Employee> listPage(Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            pageable = PageRequest.of(0, Integer.MAX_VALUE);
        }
        String cacheKey = pageable.getPageNumber() + ":" + pageable.getPageSize() + ":" + pageable.getSort();
        Cache cache = cache("employee-pages");
        if (cache != null) {
            Page<Employee> cached = cache.get(cacheKey, Page.class);
            if (cached != null) {
                log.info("CACHE HIT employee-pages key=[{}] records={}", cacheKey, cached.getNumberOfElements());
                return cached;
            }
        }
        log.info("CACHE MISS employee-pages key=[{}] -> querying DB", cacheKey);
        Page<Employee> result = employeeRepository.findFilteredPage(null, null, "", EmployeeRepository.buildPrefix(""), pageable);
        if (cache != null) {
            cache.put(cacheKey, detachEmployeePageForCache(result));
        }
        log.info("LOADED {} employee records into employee-pages cache key=[{}]", result.getNumberOfElements(), cacheKey);
        return result;
    }

    @Transactional(readOnly = true)
    public Page<Employee> search(String query, Pageable pageable) {
        String q = query == null ? "" : query.trim();
        return employeeRepository.search(q, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Employee> filterPage(com.vns.healthcare.domain.EmployeeStatus status,
                                    com.vns.healthcare.domain.Designation designation,
                                    String query,
                                    Pageable pageable) {
        String q = query == null ? "" : query.trim();
        return employeeRepository.findFilteredPage(status, designation, q, EmployeeRepository.buildPrefix(q), pageable);
    }

    @Transactional(readOnly = true)
    public Page<Employee> findByStatus(EmployeeStatus status, Pageable pageable) {
        String q = "";
        return employeeRepository.findFilteredByStatusPage(status, q, EmployeeRepository.buildPrefix(q), pageable);
    }

    @Transactional(readOnly = true)
    public Page<Employee> searchByStatus(String query, EmployeeStatus status, Pageable pageable) {
        String q = query == null ? "" : query.trim();
        return employeeRepository.findFilteredByStatusPage(status, q, EmployeeRepository.buildPrefix(q), pageable);
    }

    @Transactional(readOnly = true)
    public List<Employee> activeStaff() {
        Cache cache = cache("employee-active");
        String cacheKey = "all";
        if (cache != null) {
            List<Employee> cached = cache.get(cacheKey, List.class);
            if (cached != null) {
                log.info("CACHE HIT employee-active key=[{}] records={}", cacheKey, cached.size());
                return cached;
            }
        }
        log.info("CACHE MISS employee-active key=[{}] -> querying DB", cacheKey);
        List<Employee> result = employeeRepository.findAllActive(EmployeeStatus.ACTIVE);
        if (cache != null) {
            cache.put(cacheKey, detachEmployeeListForCache(result));
        }
        log.info("LOADED {} employee records into employee-active cache key=[{}]", result.size(), cacheKey);
        return result;
    }

    @Transactional(readOnly = true)
    public List<Employee> activeStaffSuggestions(int limit) {
        int max = Math.max(1, Math.min(limit, 200));
        return employeeRepository.findActiveStaffByEmpCode(EmployeeStatus.ACTIVE, PageRequest.of(0, max));
    }

    @Transactional(readOnly = true)
    public List<String> searchSuggestions(String query, int limit) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        String prefix = EmployeeRepository.buildPrefix(q);
        return employeeRepository.findSuggestions(prefix, PageRequest.of(0, Math.max(limit, 1)))
                .stream()
                .flatMap(e -> java.util.stream.Stream.of(
                        e.getFullName(),
                        e.getMobileNo(),
                        e.getEmpCode(),
                        e.getAadharNumber()))
                .filter(v -> v != null && !v.trim().isEmpty())
                .distinct()
                .sorted()
                .limit(Math.max(limit, 1))
                .collect(java.util.stream.Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<Employee> activeStaffPage(int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.max(size, 1));
        String cacheKey = page + ":" + size;
        Cache cache = cache("employee-active-pages");
        if (cache != null) {
            Page<Employee> cached = cache.get(cacheKey, Page.class);
            if (cached != null) {
                log.info("CACHE HIT employee-active-pages key=[{}] records={}", cacheKey, cached.getNumberOfElements());
                return cached;
            }
        }
        log.info("CACHE MISS employee-active-pages key=[{}] -> querying DB", cacheKey);
        Page<Employee> result = employeeRepository.findActivePage(EmployeeStatus.ACTIVE, pageable);
        if (cache != null) {
            cache.put(cacheKey, detachEmployeePageForCache(result));
        }
        log.info("LOADED {} employee records into employee-active-pages cache key=[{}]", result.getNumberOfElements(), cacheKey);
        return result;
    }

    @Transactional(readOnly = true)
    public Page<Employee> searchActiveStaffPage(String query, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.max(size, 1));
        return employeeRepository.searchByStatus(query, EmployeeStatus.ACTIVE, pageable);
    }

    @Transactional(readOnly = true)
    public long countActiveStaff() {
        return employeeRepository.countByStatus(EmployeeStatus.ACTIVE);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "employeeById", key = "#id")
    public Employee get(Long id) {
        Cache cache = cache("employeeById");
        if (cache != null && cache.get(id, Employee.class) != null) {
            log.info("CACHE HIT employeeById key=[{}]", id);
        } else {
            log.info("CACHE MISS employeeById key=[{}] -> querying DB", id);
        }
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Employee not found"));
        if (cache != null) {
            cache.put(id, detachEmployeeForCache(employee));
        }
        return employee;
    }

    @Transactional(readOnly = true)
    public Employee getWithDocuments(Long id) {
        return employeeRepository.findWithDocuments(id)
                .orElseThrow(() -> new BusinessException("Employee not found"));
    }

    @Transactional
    @CacheEvict(value = {"employee-lists", "employee-pages", "employee-active", "employee-active-pages", "employeeById", "dashboard-stats", "attendance-summary", "salary-register"}, allEntries = true)
    public Employee create(EmployeeForm form, MultipartFile[] documents) {
        log.info("Creating employee with Aadhar [{}] and name [{}]", form.getAadharNumber(), form.getFullName());
        if (employeeRepository.existsByAadharNumber(form.getAadharNumber())) {
            log.warn("Employee creation blocked: duplicate Aadhar [{}]", form.getAadharNumber());
            throw new BusinessException("An employee with this Aadhar number already exists");
        }
        Employee employee = new Employee();
        employee.setEmpCode(codeGeneratorService.nextEmployeeCode());
        applyForm(employee, form);
        employee = employeeRepository.save(employee);
        storeDocumentsIfPresent(employee, documents);
        refreshEmployeeCachesSafely();
        log.info("Employee created successfully with id [{}] and code [{}]", employee.getId(), employee.getEmpCode());
        return employee;
    }

    @Transactional
    @CacheEvict(value = {"employee-lists", "employee-pages", "employee-active", "employee-active-pages", "employeeById", "dashboard-stats", "attendance-summary", "salary-register"}, allEntries = true)
    public Employee update(Long id, EmployeeForm form) {
        Employee employee = get(id);
        log.info("Updating employee id [{}] with Aadhar [{}]", id, form.getAadharNumber());
        if (employeeRepository.existsByAadharNumberAndIdNot(form.getAadharNumber(), id)) {
            log.warn("Employee update blocked for id [{}]: duplicate Aadhar [{}]", id, form.getAadharNumber());
            throw new BusinessException("An employee with this Aadhar number already exists");
        }
        applyForm(employee, form);
        Employee saved = employeeRepository.save(employee);
        refreshEmployeeCachesSafely();
        log.info("Employee id [{}] updated successfully", saved.getId());
        return saved;
    }

    @Transactional
    @CacheEvict(value = {"employee-lists", "employee-pages", "employee-active", "employee-active-pages", "employeeById", "dashboard-stats", "attendance-summary", "salary-register"}, allEntries = true)
    public void delete(Long id) {
        Employee employee = get(id);
        log.info("Deleting employee id [{}] [{}]", id, employee.getFullName());

        List<Attendance> attendanceRecords = attendanceRepository.findByEmployeeId(id);
        if (!attendanceRecords.isEmpty()) {
            attendanceRepository.deleteAll(attendanceRecords);
            log.info("Removed {} attendance records for employee [{}]", attendanceRecords.size(), id);
        }

        List<SalaryPayment> salaryPayments = salaryPaymentRepository.findByEmployeeId(id);
        if (!salaryPayments.isEmpty()) {
            salaryPaymentRepository.deleteAll(salaryPayments);
            log.info("Removed {} salary payment records for employee [{}]", salaryPayments.size(), id);
        }

        List<CustomerDuty> duties = customerDutyRepository.findByEmployeeId(id);
        if (!duties.isEmpty()) {
            for (CustomerDuty duty : duties) {
                duty.setEmployee(null);
            }
            customerDutyRepository.saveAll(duties);
            log.info("Cleared {} duty assignments for employee [{}]", duties.size(), id);
        }

        List<Customer> assignedCustomers = customerRepository.findByAssignedEmployeeId(id);
        if (!assignedCustomers.isEmpty()) {
            for (Customer customer : assignedCustomers) {
                customer.setAssignedEmployee(null);
                if (customer.getStatus() == CustomerStatus.ASSIGNED) {
                    customer.setStatus(CustomerStatus.NEW);
                }
            }
            customerRepository.saveAll(assignedCustomers);
            log.info("Unassigned employee [{}] from {} customer records", id, assignedCustomers.size());
        }

        employeeRepository.delete(employee);
        refreshEmployeeCachesSafely();
        log.info("Employee id [{}] deleted successfully", id);
    }

    @Transactional
    @CacheEvict(value = {"employee-lists", "employee-pages", "employee-active", "employeeById"}, allEntries = true)
    public void updateTraining(Long id, TrainingStatus status, String notes) {
        Employee employee = get(id);
        log.info("Updating training for employee id [{}] to status [{}]", id, status);
        employee.setTrainingStatus(status);
        employee.setTrainingNotes(notes);
        employeeRepository.save(employee);
        refreshEmployeeCachesSafely();
    }

    @Transactional
    @CacheEvict(value = {"employee-lists", "employee-pages", "employee-active", "employeeById"}, allEntries = true)
    public void onboard(Long id, LocalDate salaryStartDate) {
        Employee employee = get(id);
        log.info("Onboarding employee id [{}] with salary start date [{}]", id, salaryStartDate);
        employee.setOnboarded(true);
        employee.setSalaryStartDate(salaryStartDate == null ? LocalDate.now() : salaryStartDate);
        employee.setStatus(EmployeeStatus.ACTIVE);
        employeeRepository.save(employee);
        refreshEmployeeCachesSafely();
    }

    @Transactional
    @CacheEvict(value = {"employee-lists", "employee-pages", "employee-active", "employeeById"}, allEntries = true)
    public void resign(Long id) {
        Employee employee = employeeRepository.findWithDocuments(id)
                .orElseThrow(() -> new BusinessException("Employee not found"));
        log.info("Resigning employee id [{}] [{}]", id, employee.getFullName());

        List<CustomerDuty> duties = customerDutyRepository.findByEmployeeId(id);
        if (!duties.isEmpty()) {
            for (CustomerDuty duty : duties) {
                duty.setEmployee(null);
            }
            customerDutyRepository.saveAll(duties);
            log.info("Cleared {} duty assignments for resigned employee [{}]", duties.size(), id);
        }

        List<Customer> assignedCustomers = customerRepository.findByAssignedEmployeeId(id);
        if (!assignedCustomers.isEmpty()) {
            for (Customer customer : assignedCustomers) {
                customer.setAssignedEmployee(null);
                if (customer.getStatus() == CustomerStatus.ASSIGNED) {
                    customer.setStatus(CustomerStatus.NEW);
                }
            }
            customerRepository.saveAll(assignedCustomers);
            log.info("Released employee [{}] from {} customer assignments", id, assignedCustomers.size());
        }

        employee.setStatus(EmployeeStatus.RESIGNED);
        employeeRepository.save(employee);
        refreshEmployeeCachesSafely();
        log.info("Employee id [{}] marked as resigned", id);
    }

    @Transactional
    @CacheEvict(value = {"employee-lists", "employee-pages", "employee-active", "employeeById"}, allEntries = true)
    public void addDocuments(Long id, MultipartFile[] files) {
        if (files == null || files.length == 0) {
            log.warn("Employee document upload rejected for id [{}]: no files", id);
            throw new BusinessException("Choose one or more documents to upload");
        }
        Set<String> seen = new HashSet<String>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            String fingerprint = fingerprint(file);
            if (!seen.add(fingerprint)) {
                continue;
            }
            long maxBytes = file.getContentType() != null && file.getContentType().toLowerCase().startsWith("image/")
                    ? FileStorageService.MAX_IMAGE_BYTES
                    : FileStorageService.MAX_DOCUMENT_BYTES;
            if (file.getSize() > maxBytes) {
                throw new BusinessException("File is too large. Maximum allowed size is " + (maxBytes / (1024 * 1024)) + " MB.");
            }
        }
        storeDocumentsIfPresent(get(id), files);
    }

    @Transactional
    @CacheEvict(value = {"employee-lists", "employee-pages", "employee-active", "employeeById"}, allEntries = true)
    public void addPassportPhoto(Long id, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Choose a passport size photo to upload");
        }
        String contentType = file.getContentType();
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        boolean allowed = "image/png".equalsIgnoreCase(contentType)
                || "image/jpeg".equalsIgnoreCase(contentType)
                || filename.endsWith(".png")
                || filename.endsWith(".jpg")
                || filename.endsWith(".jpeg");
        if (!allowed) {
            throw new BusinessException("Only PNG or JPG/JPEG passport size photos are allowed");
        }
        Employee employee = get(id);
        storeDocumentIfPresent(employee, file);
    }

    @Transactional(readOnly = true)
    public List<EmployeeDocument> getDocuments(Long employeeId, String documentType) {
        return documentRepository.findByEmployeeIdAndDocumentType(employeeId, documentType);
    }

    @Transactional(readOnly = true)
    public EmployeeDocument getPassportPhoto(Long employeeId) {
        if (employeeId == null) {
            return null;
        }
        List<EmployeeDocument> docs = documentRepository.findByEmployeeIdAndDocumentType(employeeId, "PHOTO");
        return docs == null || docs.isEmpty() ? null : docs.get(0);
    }

    @Transactional(readOnly = true)
    public EmployeeDocument getDocument(Long employeeId, Long documentId) {
        EmployeeDocument document = documentRepository.findById(documentId)
                .orElseThrow(() -> new BusinessException("Document not found"));
        if (!document.getEmployee().getId().equals(employeeId)) {
            throw new BusinessException("Document does not belong to this employee");
        }
        return document;
    }

    @Transactional
    @CacheEvict(value = {"employee-lists", "employee-pages", "employee-active", "employeeById"}, allEntries = true)
    public void deleteDocument(Long employeeId, Long documentId) {
        EmployeeDocument document = documentRepository.findById(documentId)
                .orElseThrow(() -> new BusinessException("Document not found"));
        if (!document.getEmployee().getId().equals(employeeId)) {
            throw new BusinessException("Document does not belong to this employee");
        }
        // delete file and record
        fileStorageService.delete(document);
        documentRepository.delete(document);
        log.info("Deleted employee document id [{}] for employee [{}]", documentId, employeeId);
    }

    private void applyForm(Employee employee, EmployeeForm form) {
        employee.setFullName(form.getFullName().trim());
        employee.setMobileNo(form.getMobileNo().trim());
        employee.setJoiningDate(form.getJoiningDate());
        employee.setGender(Gender.valueOf(form.getGender()));
        employee.setDateOfBirth(form.getDateOfBirth());
        employee.setReferredBy(blankToNull(form.getReferredBy()));
        employee.setFullAddress(form.getFullAddress().trim());
        employee.setAadharNumber(form.getAadharNumber().trim());
        employee.setNoOfExperience(form.getNoOfExperience());
        employee.setSalary(form.getSalary());
        if (form.getDesignation() != null && !form.getDesignation().trim().isEmpty()) {
            try {
                employee.setDesignation(com.vns.healthcare.domain.Designation.valueOf(form.getDesignation()));
            } catch (IllegalArgumentException ex) {
                // ignore invalid designation values to be defensive
            }
        } else {
            employee.setDesignation(null);
        }
        employee.setEmail(blankToNull(form.getEmail()));
        employee.setMaritalStatus(blankToNull(form.getMaritalStatus()));
        java.util.Set<String> languages = new java.util.HashSet<String>();
        if (form.getKnownLanguages() != null) {
            for (String language : form.getKnownLanguages()) {
                if (language == null) continue;
                String normalized = language.trim();
                if (!normalized.isEmpty()) {
                    languages.add(normalized.toUpperCase());
                }
            }
        }
        employee.setKnownLanguages(languages);
    }

    @Transactional(readOnly = true)
    public List<Employee> activeCareStaff() {
        List<Employee> all = employeeRepository.findAllActive(EmployeeStatus.ACTIVE);
        java.util.Set<com.vns.healthcare.domain.Designation> allowed = new java.util.HashSet<>();
        allowed.add(com.vns.healthcare.domain.Designation.CARE_GIVER);
        allowed.add(com.vns.healthcare.domain.Designation.NURSE);
        allowed.add(com.vns.healthcare.domain.Designation.DOCTOR);
        allowed.add(com.vns.healthcare.domain.Designation.PHYSIOTHERAPY);
        java.util.List<Employee> out = new java.util.ArrayList<>();
        for (Employee e : all) {
            if (e.getDesignation() != null && allowed.contains(e.getDesignation())) {
                out.add(e);
            }
        }
        return out;
    }

    @Transactional(readOnly = true)
    public List<Employee> activeCareStaffAvailable(Long currentCustomerId) {
        List<Employee> all = activeCareStaff();
        java.util.Set<Long> unavailableEmployeeIds = new java.util.HashSet<>();
        unavailableEmployeeIds.addAll(customerRepository.findAssignedEmployeeIds());
        unavailableEmployeeIds.addAll(customerDutyRepository.findDistinctEmployeeIds());

        java.util.List<Employee> out = new java.util.ArrayList<>();
        for (Employee employee : all) {
            if (employee == null || employee.getId() == null) {
                continue;
            }
            if (currentCustomerId != null && employee.getId().equals(currentCustomerId)) {
                out.add(employee);
                continue;
            }
            if (!unavailableEmployeeIds.contains(employee.getId())) {
                out.add(employee);
            }
        }
        return out;
    }

    @Transactional(readOnly = true)
    public java.util.Map<Long, com.vns.healthcare.domain.AttendanceStatus> todayAttendanceStatusMap() {
        java.time.LocalDate today = java.time.LocalDate.now();
        java.util.Map<Long, com.vns.healthcare.domain.AttendanceStatus> map = new java.util.HashMap<>();
        for (com.vns.healthcare.repository.AttendanceStatusProjection row : attendanceRepository.findStatusByDate(today)) {
            if (row.getEmployeeId() == null || row.getStatus() == null) {
                continue;
            }
            map.put(row.getEmployeeId(), com.vns.healthcare.domain.AttendanceStatus.valueOf(row.getStatus()));
        }
        return map;
    }

    @Transactional(readOnly = true)
    public java.util.Set<Long> presentTodayEmployeeIds() {
        return presentTodayEmployeeIds(todayAttendanceStatusMap());
    }

    @Transactional(readOnly = true)
    public java.util.Set<Long> presentTodayEmployeeIds(java.util.Map<Long, com.vns.healthcare.domain.AttendanceStatus> attendanceMap) {
        java.util.Set<Long> ids = new java.util.HashSet<>();
        for (java.util.Map.Entry<Long, com.vns.healthcare.domain.AttendanceStatus> e : attendanceMap.entrySet()) {
            com.vns.healthcare.domain.AttendanceStatus s = e.getValue();
            if (s == com.vns.healthcare.domain.AttendanceStatus.PRESENT || s == com.vns.healthcare.domain.AttendanceStatus.HALF_DAY) {
                ids.add(e.getKey());
            }
        }
        return ids;
    }

    private void storeDocumentIfPresent(Employee employee, MultipartFile file) {
        if (file == null || file.isEmpty()) return;
        storeDocumentsIfPresent(employee, new MultipartFile[]{file}, "PHOTO");
    }

    private void storeDocumentsIfPresent(Employee employee, MultipartFile[] files) {
        storeDocumentsIfPresent(employee, files, "DOCUMENT");
    }

    private void storeDocumentsIfPresent(Employee employee, MultipartFile[] files, String documentType) {
        if (files == null || files.length == 0) return;
        Set<String> seen = new HashSet<String>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) continue;
            String fingerprint = fingerprint(file);
            if (!seen.add(fingerprint)) {
                continue;
            }
            if (documentRepository.existsByEmployeeIdAndDocumentTypeAndOriginalFilenameAndFileSizeAndContentType(
                    employee.getId(),
                    documentType,
                    file.getOriginalFilename(),
                    file.getSize(),
                    file.getContentType())) {
                log.info("Skipping duplicate employee {} upload for employee id [{}], file [{}]", documentType.toLowerCase(), employee.getId(), file.getOriginalFilename());
                continue;
            }
            try {
                MultipartFile safeFile = fileStorageService.normalizeUpload(file, false);
                String stored = fileStorageService.store(employee.getId(), safeFile);
                EmployeeDocument document = new EmployeeDocument();
                document.setEmployee(employee);
                document.setOriginalFilename(safeFile.getOriginalFilename());
                document.setStoredFilename(stored);
                document.setContentType(safeFile.getContentType());
                document.setFileSize(safeFile.getSize());
                document.setDocumentType(documentType);
                document.setFileData(safeFile.getBytes());
                documentRepository.save(document);
                log.info("Stored employee {} document [{}] for employee id [{}]", documentType.toLowerCase(), safeFile.getOriginalFilename(), employee.getId());
            } catch (IOException ex) {
                log.error("Failed to store employee {} document for employee id [{}]", documentType.toLowerCase(), employee.getId(), ex);
                throw new BusinessException("Could not store one of the uploaded documents");
            }
        }
    }

    private Cache cache(String cacheName) {
        return cacheManager == null ? null : cacheManager.getCache(cacheName);
    }

    private java.util.List<Employee> detachEmployeeListForCache(java.util.List<Employee> employees) {
        if (employees == null) {
            return null;
        }
        java.util.List<Employee> detached = new java.util.ArrayList<Employee>();
        for (Employee employee : employees) {
            detached.add(detachEmployeeForCache(employee));
        }
        return detached;
    }

    private org.springframework.data.domain.Page<Employee> detachEmployeePageForCache(org.springframework.data.domain.Page<Employee> page) {
        if (page == null) {
            return null;
        }
        return new org.springframework.data.domain.PageImpl<Employee>(
                detachEmployeeListForCache(page.getContent()),
                page.getPageable(),
                page.getTotalElements());
    }

    private Employee detachEmployeeForCache(Employee employee) {
        if (employee == null) {
            return null;
        }
        Employee detached = new Employee();
        detached.setId(employee.getId());
        detached.setEmpCode(employee.getEmpCode());
        detached.setFullName(employee.getFullName());
        detached.setMobileNo(employee.getMobileNo());
        detached.setJoiningDate(employee.getJoiningDate());
        detached.setGender(employee.getGender());
        detached.setDateOfBirth(employee.getDateOfBirth());
        detached.setReferredBy(employee.getReferredBy());
        detached.setFullAddress(employee.getFullAddress());
        detached.setAadharNumber(employee.getAadharNumber());
        detached.setTrainingStatus(employee.getTrainingStatus());
        detached.setTrainingNotes(employee.getTrainingNotes());
        detached.setOnboarded(employee.isOnboarded());
        detached.setNoOfExperience(employee.getNoOfExperience());
        detached.setSalary(employee.getSalary());
        detached.setSalaryStartDate(employee.getSalaryStartDate());
        detached.setStatus(employee.getStatus());
        detached.setDesignation(employee.getDesignation());
        detached.setEmail(employee.getEmail());
        detached.setMaritalStatus(employee.getMaritalStatus());
        detached.setKnownLanguages(employee.getKnownLanguages() == null ? new java.util.HashSet<String>() : new java.util.HashSet<String>(employee.getKnownLanguages()));
        detached.setDocuments(new java.util.ArrayList<EmployeeDocument>());
        return detached;
    }

    private void refreshEmployeeCachesSafely() {
        if (cacheRefreshService != null) {
            cacheRefreshService.refreshEmployeeCaches();
        }
    }

    private String fingerprint(MultipartFile file) {
        try {
            byte[] bytes = file.getBytes();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return file.getOriginalFilename() + "::" + sb.toString();
        } catch (Exception ex) {
            return file.getOriginalFilename() + "::" + file.getSize();
        }
    }

    private String blankToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}
