package com.hrms.seed;

import com.hrms.entity.Employee;
import com.hrms.entity.LeaveRequest;
import com.hrms.enums.LeaveStatus;
import com.hrms.repository.EmployeeRepository;
import com.hrms.repository.LeaveRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoLeaveFillerTest {

    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 18);

    private EmployeeRepository employeeRepository;
    private LeaveRequestRepository leaveRequestRepository;
    private DemoLeaveFiller filler;

    @BeforeEach
    void setUp() {
        employeeRepository = mock(EmployeeRepository.class);
        leaveRequestRepository = mock(LeaveRequestRepository.class);
        filler = new DemoLeaveFiller(employeeRepository, leaveRequestRepository);
        when(employeeRepository.findByEmployeeCode(anyString()))
                .thenAnswer(call -> Optional.of(employee(call.getArgument(0))));
    }

    @Test
    void fillsAnEmptyApprovalListBackUp() {
        when(leaveRequestRepository.findByStatus(LeaveStatus.PENDING)).thenReturn(List.of());

        filler.fill(FRIDAY);

        assertThat(saved()).hasSize(DemoLeaveFiller.WANTED_PENDING);
    }

    @Test
    void createsNothingWhileEnoughRequestsAreWaiting() {
        List<LeaveRequest> waiting = new ArrayList<>();
        for (int i = 0; i < DemoLeaveFiller.WANTED_PENDING; i++) {
            waiting.add(pending(employee("EMP0" + (30 + i))));
        }
        when(leaveRequestRepository.findByStatus(LeaveStatus.PENDING)).thenReturn(waiting);

        filler.fill(FRIDAY);

        verify(leaveRequestRepository, never()).saveAll(any());
    }

    @Test
    void topsUpOnlyWhatIsMissing() {
        when(leaveRequestRepository.findByStatus(LeaveStatus.PENDING))
                .thenReturn(List.of(pending(employee("EMP030")), pending(employee("EMP031"))));

        filler.fill(FRIDAY);

        assertThat(saved()).hasSize(DemoLeaveFiller.WANTED_PENDING - 2);
    }

    @Test
    void skipsAnEmployeeWhoIsAlreadyWaiting() {
        Employee waiting = employee("EMP004");
        when(leaveRequestRepository.findByStatus(LeaveStatus.PENDING)).thenReturn(List.of(pending(waiting)));

        filler.fill(FRIDAY);

        assertThat(saved()).extracting(leave -> leave.getEmployee().getId())
                .doesNotContain(waiting.getId());
    }

    @Test
    void everyRequestStartsInTheFutureAndIsSpreadOut() {
        when(leaveRequestRepository.findByStatus(LeaveStatus.PENDING)).thenReturn(List.of());

        filler.fill(FRIDAY);

        List<LeaveRequest> created = saved();
        assertThat(created).allSatisfy(leave -> {
            assertThat(leave.getStartDate()).isAfter(FRIDAY);
            assertThat(leave.getEndDate()).isAfterOrEqualTo(leave.getStartDate());
            assertThat(leave.getStatus()).isEqualTo(LeaveStatus.PENDING);
        });
        // The last request is months out, so the list does not look like one busy week
        assertThat(created.get(created.size() - 1).getStartDate()).isAfter(FRIDAY.plusMonths(4));
    }

    @SuppressWarnings("unchecked")
    private List<LeaveRequest> saved() {
        var captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(leaveRequestRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    private static Employee employee(String code) {
        Employee employee = new Employee();
        employee.setId((long) code.hashCode());
        employee.setEmployeeCode(code);
        return employee;
    }

    private static LeaveRequest pending(Employee employee) {
        LeaveRequest leave = new LeaveRequest();
        leave.setEmployee(employee);
        leave.setStatus(LeaveStatus.PENDING);
        return leave;
    }
}
