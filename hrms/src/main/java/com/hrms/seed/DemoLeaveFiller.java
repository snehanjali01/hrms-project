package com.hrms.seed;

import com.hrms.entity.Employee;
import com.hrms.entity.LeaveRequest;
import com.hrms.enums.LeaveStatus;
import com.hrms.repository.EmployeeRepository;
import com.hrms.repository.LeaveRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Keeps leave requests waiting for approval in the demo. Visitors approve or reject them, so without this
 * the dashboard would be empty for everyone who comes later. Runs on every start in demo mode and tops the
 * list back up to {@link #WANTED_PENDING}, with dates spread over the coming months.
 */
@Component
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
@RequiredArgsConstructor
public class DemoLeaveFiller {

    /** How many requests should be waiting for approval when the demo starts. */
    static final int WANTED_PENDING = 5;

    /** One request per employee, far enough apart that the list looks like a real planning board. */
    private record Planned(String employeeCode, int weeksAhead, int days, String reason) {
    }

    private static final List<Planned> PLANNED = List.of(
            new Planned("EMP004", 2, 2, "Family function"),
            new Planned("EMP005", 4, 1, "Medical appointment"),
            new Planned("EMP011", 8, 3, "Travel"),
            new Planned("EMP016", 13, 2, "Personal work"),
            new Planned("EMP019", 20, 1, "House shifting"));

    private final EmployeeRepository employeeRepository;
    private final LeaveRequestRepository leaveRequestRepository;

    public void fill(LocalDate today) {
        List<LeaveRequest> pending = leaveRequestRepository.findByStatus(LeaveStatus.PENDING);
        if (pending.size() >= WANTED_PENDING) {
            return;
        }
        Set<Long> alreadyWaiting = pending.stream()
                .map(leave -> leave.getEmployee().getId())
                .collect(Collectors.toSet());
        LocalDate monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));

        List<LeaveRequest> created = new ArrayList<>();
        for (Planned planned : PLANNED) {
            if (pending.size() + created.size() >= WANTED_PENDING) {
                break;
            }
            Optional<Employee> employee = employeeRepository.findByEmployeeCode(planned.employeeCode());
            if (employee.isEmpty() || alreadyWaiting.contains(employee.get().getId())) {
                continue;
            }
            created.add(newRequest(employee.get(), monday.plusWeeks(planned.weeksAhead()), planned));
        }
        leaveRequestRepository.saveAll(created);
    }

    private static LeaveRequest newRequest(Employee employee, LocalDate start, Planned planned) {
        LeaveRequest leave = new LeaveRequest();
        leave.setEmployee(employee);
        leave.setStartDate(start);
        leave.setEndDate(start.plusDays(planned.days() - 1L));
        leave.setReason(planned.reason());
        leave.setStatus(LeaveStatus.PENDING);
        return leave;
    }
}
