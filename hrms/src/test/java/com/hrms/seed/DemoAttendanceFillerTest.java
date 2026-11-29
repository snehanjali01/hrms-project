package com.hrms.seed;

import com.hrms.entity.Attendance;
import com.hrms.entity.Employee;
import com.hrms.enums.AttendanceStatus;
import com.hrms.repository.AttendanceRepository;
import com.hrms.repository.EmployeeRepository;
import com.hrms.repository.LeaveRequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DemoAttendanceFillerTest {

    /** Wednesday. January 2024 has 23 working days; February up to the 7th has 5. */
    private static final LocalDate TODAY = LocalDate.of(2024, 2, 7);

    @Mock private EmployeeRepository employeeRepository;
    @Mock private AttendanceRepository attendanceRepository;
    @Mock private LeaveRequestRepository leaveRequestRepository;

    @InjectMocks private DemoAttendanceFiller filler;

    @Captor private ArgumentCaptor<List<Attendance>> saved;

    private Employee employee(String code, String email) {
        Employee e = new Employee();
        e.setId(1L);
        e.setEmployeeCode(code);
        e.setEmail(email);
        return e;
    }

    private List<Attendance> fillFor(Employee employee) {
        when(employeeRepository.findAll()).thenReturn(List.of(employee));
        filler.fill(TODAY);
        verify(attendanceRepository).saveAll(saved.capture());
        return new ArrayList<>(saved.getValue());
    }

    @Test
    void demoEmployeeKeepsTwoAbsencesAndOneHalfDayInAFullMonth() {
        List<Attendance> january = fillFor(employee("EMP004", "employee@demo.hrms")).stream()
                .filter(a -> a.getAttendanceDate().getMonthValue() == 1)
                .toList();

        assertThat(january).hasSize(21);
        assertThat(january).filteredOn(a -> a.getStatus() == AttendanceStatus.HALF_DAY).hasSize(1);
    }

    @Test
    void loginAccountsGetNoRecordForTodaySoTheyCanCheckIn() {
        List<Attendance> records = fillFor(employee("EMP001", "admin@demo.hrms"));

        // 23 days of January plus February 1, 2, 5 and 6
        assertThat(records).hasSize(27);
        assertThat(records).noneMatch(a -> a.getAttendanceDate().equals(TODAY));
    }

    @Test
    void otherStaffAreCheckedInTodayWithoutACheckOut() {
        List<Attendance> records = fillFor(employee("EMP005", "aarav@demo.hrms"));

        assertThat(records).filteredOn(a -> a.getAttendanceDate().equals(TODAY))
                .singleElement()
                .satisfies(a -> assertThat(a.getCheckOutTime()).isNull());
    }

    @Test
    void existingRecordsAreNotDuplicated() {
        Attendance existing = new Attendance();
        existing.setAttendanceDate(LocalDate.of(2024, 1, 1));
        existing.setCheckOutTime(java.time.ZonedDateTime.now());
        when(attendanceRepository.findByEmployeeIdAndAttendanceDateBetween(1L, LocalDate.of(2024, 1, 1), TODAY))
                .thenReturn(List.of(existing));

        List<Attendance> records = fillFor(employee("EMP001", "admin@demo.hrms"));

        assertThat(records).hasSize(26);
    }

    @Test
    void employeesThatAreNotDemoDataAreLeftAlone() {
        when(employeeRepository.findAll()).thenReturn(List.of(employee("EMP001", "someone@company.example")));

        filler.fill(TODAY);

        verifyNoInteractions(attendanceRepository);
    }

    @Test
    void staffCodesAndEmailsAreUnique() {
        assertThat(DemoDataSeeder.STAFF).extracting(DemoDataSeeder.Staff::code).doesNotHaveDuplicates();
        assertThat(DemoDataSeeder.STAFF).extracting(s -> s.firstName().toLowerCase()).doesNotHaveDuplicates();
    }
}
