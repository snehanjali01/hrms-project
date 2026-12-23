package com.hrms.service;

import com.hrms.entity.Attendance;
import com.hrms.repository.AttendanceRepository;
import com.hrms.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttendanceServiceTest {

    @Mock
    private AttendanceRepository attendanceRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @InjectMocks
    private AttendanceService attendanceService;

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    @Test
    void readsOneDayFromTheDatabaseInsteadOfTheWholeTable() {
        when(attendanceRepository.findByAttendanceDate(TODAY)).thenReturn(List.of(new Attendance()));

        List<Attendance> records = attendanceService.getAllAttendance(TODAY);

        assertThat(records).hasSize(1);
        verify(attendanceRepository).findByAttendanceDate(TODAY);
        verify(attendanceRepository, never()).findAll();
    }

    @Test
    void stillReturnsEverythingWhenNoDateIsGiven() {
        when(attendanceRepository.findAll()).thenReturn(List.of(new Attendance(), new Attendance()));

        List<Attendance> records = attendanceService.getAllAttendance();

        assertThat(records).hasSize(2);
        verify(attendanceRepository).findAll();
        verify(attendanceRepository, never()).findByAttendanceDate(any());
    }

    @Test
    void narrowsOneEmployeeToASingleDay() {
        when(attendanceRepository.findByEmployeeIdAndAttendanceDate(7L, TODAY))
                .thenReturn(Optional.of(new Attendance()));

        List<Attendance> records = attendanceService.getAttendanceByEmployee(7L, TODAY);

        assertThat(records).hasSize(1);
        verify(attendanceRepository, never()).findByEmployeeId(any());
    }

    @Test
    void returnsNothingWhenThatEmployeeHasNoRecordThatDay() {
        when(attendanceRepository.findByEmployeeIdAndAttendanceDate(7L, TODAY))
                .thenReturn(Optional.empty());

        assertThat(attendanceService.getAttendanceByEmployee(7L, TODAY)).isEmpty();
    }

    @Test
    void keepsTheFullHistoryForAnEmployeeWhenNoDateIsGiven() {
        when(attendanceRepository.findByEmployeeId(7L))
                .thenReturn(List.of(new Attendance(), new Attendance(), new Attendance()));

        assertThat(attendanceService.getAttendanceByEmployee(7L)).hasSize(3);
    }
}
