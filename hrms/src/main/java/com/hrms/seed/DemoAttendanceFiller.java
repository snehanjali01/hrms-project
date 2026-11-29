package com.hrms.seed;

import com.hrms.entity.Attendance;
import com.hrms.entity.Employee;
import com.hrms.entity.LeaveRequest;
import com.hrms.enums.AttendanceStatus;
import com.hrms.enums.LeaveStatus;
import com.hrms.repository.AttendanceRepository;
import com.hrms.repository.EmployeeRepository;
import com.hrms.repository.LeaveRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Keeps demo attendance current: fills any missing working day from the start of last month up to today.
 * Runs on every start in demo mode, so the dashboard and last month's payroll stay realistic over time.
 * Existing records are never replaced.
 */
@Component
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
@RequiredArgsConstructor
public class DemoAttendanceFiller {

    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final LocalTime START = LocalTime.of(9, 30);
    private static final LocalTime HALF_DAY_END = LocalTime.of(13, 30);
    private static final LocalTime END = LocalTime.of(18, 0);
    /** The accounts visitors log in with. They get no record for today, so they can try Check In. */
    private static final int LOGIN_ACCOUNTS = 4;

    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;

    public void fill(LocalDate today) {
        LocalDate from = YearMonth.from(today).minusMonths(1).atDay(1);
        for (Employee employee : employeeRepository.findAll()) {
            int number = demoNumber(employee);
            if (number > 0) {
                fillEmployee(employee, number, from, today);
            }
        }
    }

    private void fillEmployee(Employee employee, int number, LocalDate from, LocalDate today) {
        Map<LocalDate, Attendance> existing = attendanceRepository
                .findByEmployeeIdAndAttendanceDateBetween(employee.getId(), from, today).stream()
                .collect(Collectors.toMap(Attendance::getAttendanceDate, Function.identity(), (a, b) -> a));
        List<LeaveRequest> leaves = leaveRequestRepository
                .findOverlapping(employee.getId(), LeaveStatus.APPROVED, from, today);

        List<Attendance> changes = new ArrayList<>();
        for (YearMonth month = YearMonth.from(from); !month.isAfter(YearMonth.from(today)); month = month.plusMonths(1)) {
            List<LocalDate> workingDays = DemoDataSeeder.workingDays(month);
            for (int index = 0; index < workingDays.size(); index++) {
                LocalDate day = workingDays.get(index);
                if (day.isAfter(today)) {
                    break;
                }
                boolean isToday = day.equals(today);
                Attendance record = existing.get(day);
                if (record != null) {
                    // Close earlier days that were created while they were still "today"
                    if (!isToday && number > LOGIN_ACCOUNTS && record.getCheckOutTime() == null) {
                        record.setCheckOutTime(ZonedDateTime.of(day, END, ZONE));
                        changes.add(record);
                    }
                    continue;
                }
                if (isToday && number <= LOGIN_ACCOUNTS) {
                    continue;
                }
                AttendanceStatus status = statusFor(number, index);
                if (status == null || isOnLeave(day, leaves)) {
                    continue;
                }
                changes.add(newRecord(employee, day, status, isToday));
            }
        }
        attendanceRepository.saveAll(changes);
    }

    /**
     * The repeating demo pattern; null means absent. Employee 4 (the demo employee) misses two working days
     * and works one half day each month. Admin, HR and the manager are always present.
     */
    static AttendanceStatus statusFor(int number, int workingDayIndex) {
        if (number < LOGIN_ACCOUNTS) {
            return AttendanceStatus.PRESENT;
        }
        if (number == LOGIN_ACCOUNTS) {
            if (workingDayIndex == 2 || workingDayIndex == 3) {
                return null;
            }
            return workingDayIndex == 9 ? AttendanceStatus.HALF_DAY : AttendanceStatus.PRESENT;
        }
        int slot = (workingDayIndex + number) % 11;
        if (slot == 0) {
            return null;
        }
        return slot == 5 && number % 3 == 0 ? AttendanceStatus.HALF_DAY : AttendanceStatus.PRESENT;
    }

    /** The number in a demo employee's code (EMP007 -> 7), or 0 for anyone who is not demo data. */
    private static int demoNumber(Employee employee) {
        String code = employee.getEmployeeCode();
        String email = employee.getEmail();
        if (code == null || email == null || !email.endsWith("@demo.hrms") || !code.matches("EMP\\d{3}")) {
            return 0;
        }
        return Integer.parseInt(code.substring(3));
    }

    private static boolean isOnLeave(LocalDate day, List<LeaveRequest> leaves) {
        return leaves.stream().anyMatch(l -> !day.isBefore(l.getStartDate()) && !day.isAfter(l.getEndDate()));
    }

    private static Attendance newRecord(Employee employee, LocalDate day, AttendanceStatus status, boolean isToday) {
        Attendance attendance = new Attendance();
        attendance.setEmployee(employee);
        attendance.setAttendanceDate(day);
        attendance.setCheckInTime(ZonedDateTime.of(day, START, ZONE));
        // Today is still in progress, so there is no check-out yet
        if (!isToday) {
            LocalTime end = status == AttendanceStatus.HALF_DAY ? HALF_DAY_END : END;
            attendance.setCheckOutTime(ZonedDateTime.of(day, end, ZONE));
        }
        attendance.setStatus(status);
        return attendance;
    }
}
