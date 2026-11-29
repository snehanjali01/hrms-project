package com.hrms.seed;

import com.hrms.dto.CompanyCreateRequest;
import com.hrms.dto.DepartmentCreateRequest;
import com.hrms.dto.EmployeeCreateRequest;
import com.hrms.entity.Company;
import com.hrms.entity.Department;
import com.hrms.entity.Employee;
import com.hrms.entity.LeaveRequest;
import com.hrms.entity.User;
import com.hrms.enums.LeaveStatus;
import com.hrms.repository.LeaveRequestRepository;
import com.hrms.repository.RoleRepository;
import com.hrms.repository.UserRepository;
import com.hrms.service.CompanyService;
import com.hrms.service.DepartmentService;
import com.hrms.service.EmployeeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Fills a fresh database with a small demo company: one login per role, more staff and some leave requests.
 * Off by default; enable with APP_SEED_DEMO_DATA=true. The company is only created if no user exists;
 * attendance is topped up on every start by {@link DemoAttendanceFiller}.
 */
@Component
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class DemoDataSeeder implements ApplicationRunner {

    static final String DEMO_PASSWORD = "Demo@12345";
    private static final String DEFAULT_ROLE = "EMPLOYEE";

    /** Staff without a login. {@code reportsTo} is the username of their manager. */
    record Staff(String firstName, String lastName, String code, String department, String reportsTo, int salary) {
    }

    static final List<Staff> STAFF = List.of(
            new Staff("Aarav", "Sharma", "EMP005", "Engineering", "manager", 75000),
            new Staff("Diya", "Patel", "EMP006", "Engineering", "manager", 68000),
            new Staff("Rohan", "Iyer", "EMP007", "Engineering", "manager", 82000),
            new Staff("Ananya", "Rao", "EMP008", "Engineering", "manager", 56000),
            new Staff("Karthik", "Nair", "EMP009", "Engineering", "manager", 71000),
            new Staff("Meera", "Joshi", "EMP010", "Engineering", "manager", 64000),
            new Staff("Vikram", "Singh", "EMP011", "Sales", "admin", 62000),
            new Staff("Priya", "Menon", "EMP012", "Sales", "admin", 58000),
            new Staff("Arjun", "Verma", "EMP013", "Sales", "admin", 54000),
            new Staff("Neha", "Gupta", "EMP014", "Sales", "admin", 61000),
            new Staff("Siddharth", "Das", "EMP015", "Sales", "admin", 49000),
            new Staff("Kavya", "Pillai", "EMP016", "Finance", "admin", 73000),
            new Staff("Rahul", "Bose", "EMP017", "Finance", "admin", 67000),
            new Staff("Ishita", "Kapoor", "EMP018", "Finance", "admin", 59000),
            new Staff("Manish", "Kulkarni", "EMP019", "Human Resources", "hr", 52000),
            new Staff("Sanya", "Thomas", "EMP020", "Human Resources", "hr", 48000)
    );

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final CompanyService companyService;
    private final DepartmentService departmentService;
    private final EmployeeService employeeService;
    private final DemoAttendanceFiller attendanceFiller;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        LocalDate today = LocalDate.now(DemoAttendanceFiller.ZONE);
        if (userRepository.count() == 0) {
            seedCompany(today);
            log.info("Demo data seeded: users admin, hr, manager, employee (password {})", DEMO_PASSWORD);
        }
        attendanceFiller.fill(today);
    }

    private void seedCompany(LocalDate today) {
        CompanyCreateRequest companyRequest = new CompanyCreateRequest();
        companyRequest.setName("Acme Corp");
        Company company = companyService.createCompany(companyRequest);

        Department engineering = seedDepartment("Engineering", company);
        Department humanResources = seedDepartment("Human Resources", company);
        Department sales = seedDepartment("Sales", company);
        Department finance = seedDepartment("Finance", company);

        Employee manager = seedLogin("Manager", "User", "manager", "EMP003", company, engineering, null, "MANAGER", 90000);
        Employee admin = seedLogin("Admin", "User", "admin", "EMP001", company, humanResources, null, "ADMIN", 120000);
        Employee hr = seedLogin("HR", "User", "hr", "EMP002", company, humanResources, null, "HR", 80000);
        Employee employee = seedLogin("Employee", "User", "employee", "EMP004", company, engineering,
                manager.getId(), DEFAULT_ROLE, 60000);

        List<Employee> staff = new ArrayList<>();
        for (Staff person : STAFF) {
            Department department = switch (person.department()) {
                case "Engineering" -> engineering;
                case "Sales" -> sales;
                case "Finance" -> finance;
                default -> humanResources;
            };
            Employee boss = switch (person.reportsTo()) {
                case "manager" -> manager;
                case "admin" -> admin;
                default -> hr;
            };
            EmployeeCreateRequest request = employeeRequest(person.firstName(), person.lastName(),
                    person.firstName().toLowerCase() + "@demo.hrms", person.code(), company, department, boss.getId());
            Employee saved = employeeService.createEmployee(request);
            saved.setSalary(BigDecimal.valueOf(person.salary()));
            staff.add(saved);
        }

        // Upcoming leave, so every approver has something to act on. Staff index follows the STAFF list.
        LocalDate nextWeek = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        seedLeave(employee, nextWeek.plusDays(7), 2, "Family function", LeaveStatus.PENDING, null);
        seedLeave(staff.get(0), nextWeek, 1, "Medical appointment", LeaveStatus.PENDING, null);
        seedLeave(staff.get(6), nextWeek.plusDays(1), 3, "Travel", LeaveStatus.PENDING, null);
        seedLeave(staff.get(11), nextWeek.plusDays(3), 2, "Personal work", LeaveStatus.PENDING, null);
        seedLeave(staff.get(14), nextWeek.plusDays(2), 1, "House shifting", LeaveStatus.PENDING, null);
        seedLeave(staff.get(2), nextWeek.plusDays(8), 3, "Vacation", LeaveStatus.APPROVED, manager);
        seedLeave(staff.get(8), nextWeek.plusDays(14), 2, "Wedding", LeaveStatus.APPROVED, admin);
        seedLeave(staff.get(4), nextWeek.plusDays(4), 1, "Personal work", LeaveStatus.REJECTED, manager);
    }

    static List<LocalDate> workingDays(YearMonth month) {
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate day = month.atDay(1); !day.isAfter(month.atEndOfMonth()); day = day.plusDays(1)) {
            if (day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY) {
                days.add(day);
            }
        }
        return days;
    }

    private Department seedDepartment(String name, Company company) {
        DepartmentCreateRequest request = new DepartmentCreateRequest();
        request.setName(name);
        request.setCompanyId(company.getId());
        return departmentService.createDepartment(request);
    }

    private void seedLeave(Employee employee, LocalDate start, int days, String reason,
                           LeaveStatus status, Employee approver) {
        LeaveRequest leave = new LeaveRequest();
        leave.setEmployee(employee);
        leave.setStartDate(start);
        leave.setEndDate(start.plusDays(days - 1L));
        leave.setReason(reason);
        leave.setStatus(status);
        leave.setApprovedBy(approver);
        leaveRequestRepository.save(leave);
    }

    private EmployeeCreateRequest employeeRequest(String firstName, String lastName, String email, String code,
                                                  Company company, Department department, Long managerId) {
        EmployeeCreateRequest request = new EmployeeCreateRequest();
        request.setFirstName(firstName);
        request.setLastName(lastName);
        request.setEmail(email);
        request.setEmployeeCode(code);
        request.setCompanyId(company.getId());
        request.setDepartmentId(department.getId());
        request.setManagerId(managerId);
        return request;
    }

    private Employee seedLogin(String firstName, String lastName, String username, String code,
                               Company company, Department department, Long managerId,
                               String role, int salary) {
        EmployeeCreateRequest request = employeeRequest(firstName, lastName, username + "@demo.hrms",
                code, company, department, managerId);
        request.setCreateUserAccount(true);
        request.setUsername(username);
        request.setPassword(DEMO_PASSWORD);

        Employee employee = employeeService.createEmployee(request);
        employee.setSalary(BigDecimal.valueOf(salary));

        if (!DEFAULT_ROLE.equals(role)) {
            User user = userRepository.findByEmployeeId(employee.getId()).orElseThrow();
            user.setRoles(new HashSet<>(Set.of(roleRepository.findByName(role).orElseThrow())));
        }
        return employee;
    }
}
