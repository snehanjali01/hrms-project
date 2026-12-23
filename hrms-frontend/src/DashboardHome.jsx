import { useState, useEffect } from "react";
import api from "./api";

function DashboardHome({ user, onNavigate }) {
  const [totalEmployees, setTotalEmployees] = useState(null);
  const [departments, setDepartments] = useState([]);
  const [presentToday, setPresentToday] = useState(null);
  const [pendingRequests, setPendingRequests] = useState(null);
  const [payrollPending, setPayrollPending] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  // The API enforces these rules; the UI only skips calls and cards the user cannot use
  const roles = user?.roles || [];
  const isHrOrAdmin = roles.includes("ADMIN") || roles.includes("HR");
  const isApprover = isHrOrAdmin || roles.includes("MANAGER");

  // Payroll is only generated for completed months, so the card refers to last month
  const today = new Date();
  const lastMonth = new Date(today.getFullYear(), today.getMonth() - 1, 1);
  const payrollMonth = lastMonth.getMonth() + 1;
  const payrollYear = lastMonth.getFullYear();

  useEffect(() => {
    async function fetchStats() {
      try {
        const employeesRes = await api.get("/employees", { params: { page: 0, size: 200 } });
        const total = employeesRes.data.totalElements;
        setTotalEmployees(total);
        setDepartments(countByDepartment(employeesRes.data.content));

        if (isHrOrAdmin) {
          const todayKey = new Date().toLocaleDateString("en-CA"); // local date as YYYY-MM-DD
          const [attendanceRes, payrollRes] = await Promise.all([
            // Ask for today only; the whole table is not needed to count who is in
            api.get("/attendance", { params: { date: todayKey } }),
            api.get("/payroll"), // org-wide, no employeeId filter
          ]);

          setPresentToday(
            attendanceRes.data.filter((a) => a.status === "PRESENT").length
          );

          const generated = payrollRes.data.filter(
            (p) => p.payPeriodMonth === payrollMonth && p.payPeriodYear === payrollYear
          ).length;
          setPayrollPending(Math.max(total - generated, 0));
        }

        if (isApprover) {
          const pendingRes = await api.get("/leave-requests/pending");
          setPendingRequests(pendingRes.data);
        }
      } catch (err) {
        console.error("Failed to load dashboard stats", err);
        setError("Some dashboard figures could not be loaded.");
      } finally {
        setLoading(false);
      }
    }
    fetchStats();
  }, [user.employeeId, isHrOrAdmin, isApprover, payrollMonth, payrollYear]);

  const monthName = lastMonth.toLocaleDateString("en-US", { month: "long" });

  const cards = [
    {
      label: "Total employees",
      value: totalEmployees,
      accent: "#0a1f44",
      icon: ICONS.people,
      navigateTo: "employees",
      visible: true,
    },
    {
      label: "Present today",
      value: presentToday,
      accent: "#166534",
      icon: ICONS.check,
      navigateTo: "presentToday",
      visible: isHrOrAdmin,
    },
    {
      label: "Pending leave requests",
      value: pendingRequests?.length,
      accent: "#92400e",
      icon: ICONS.calendar,
      navigateTo: "pendingLeave",
      visible: isApprover,
    },
    {
      label: `${monthName} payroll`,
      value: payrollPending === null ? null : payrollPending === 0 ? "Done" : `${payrollPending} pending`,
      accent: "#6d28d9",
      icon: ICONS.wallet,
      navigateTo: "payrollOverview",
      visible: isHrOrAdmin,
    },
  ];

  const largest = Math.max(1, ...departments.map((d) => d.count));
  const dateStr = today.toLocaleDateString("en-US", {
    weekday: "long",
    month: "long",
    day: "numeric",
    year: "numeric",
  });

  return (
    <div>
      <div style={bannerStyle}>
        <h2 style={{ fontSize: "22px", fontWeight: "700", margin: 0 }}>
          Welcome back, {user?.employeeName?.split(" ")[0] || "there"}
        </h2>
        <p style={{ fontSize: "13px", color: "rgba(245,240,230,0.75)", marginTop: "4px" }}>
          {dateStr}
        </p>
      </div>

      {error && <p style={{ color: "#b91c1c", marginBottom: "16px" }}>{error}</p>}

      <div style={cardGridStyle}>
        {cards.filter((card) => card.visible).map((card) => (
          <button
            key={card.label}
            type="button"
            onClick={() => onNavigate(card.navigateTo)}
            style={cardStyle}
          >
            <span style={{ ...iconBoxStyle, color: card.accent, background: `${card.accent}14` }}>
              <Icon path={card.icon} />
            </span>
            <span style={{ minWidth: 0 }}>
              <span style={cardLabelStyle}>{card.label}</span>
              <span style={cardValueStyle}>{loading ? "···" : card.value ?? "-"}</span>
            </span>
          </button>
        ))}
      </div>

      <div style={panelGridStyle}>
        {isApprover && (
          <section style={panelStyle}>
            <div style={panelHeaderStyle}>
              <h3 style={panelTitleStyle}>Waiting for your approval</h3>
              <button type="button" onClick={() => onNavigate("pendingLeave")} style={linkStyle}>
                Review
              </button>
            </div>
            {loading ? (
              <p style={mutedStyle}>Loading...</p>
            ) : !pendingRequests?.length ? (
              <p style={mutedStyle}>No pending leave requests</p>
            ) : (
              pendingRequests.slice(0, 5).map((request) => (
                <div key={request.id} style={rowStyle}>
                  <div style={{ minWidth: 0 }}>
                    <div style={{ fontSize: "14px", fontWeight: "600", color: "#0a1f44" }}>
                      {request.employeeName}
                    </div>
                    <div style={mutedStyle}>{request.reason || "No reason given"}</div>
                  </div>
                  <div style={{ ...mutedStyle, whiteSpace: "nowrap" }}>
                    {formatRange(request.startDate, request.endDate)}
                  </div>
                </div>
              ))
            )}
          </section>
        )}

        <section style={panelStyle}>
          <div style={panelHeaderStyle}>
            <h3 style={panelTitleStyle}>Employees by department</h3>
          </div>
          {loading ? (
            <p style={mutedStyle}>Loading...</p>
          ) : departments.length === 0 ? (
            <p style={mutedStyle}>No employees yet</p>
          ) : (
            departments.map((d) => (
              <div key={d.name} style={barRowStyle} title={`${d.name}: ${d.count}`}>
                <span style={{ fontSize: "13px", color: "#333" }}>{d.name}</span>
                <span style={{ display: "flex", alignItems: "center", gap: "8px" }}>
                  <span style={{ ...barStyle, width: `calc((100% - 32px) * ${d.count / largest})` }} />
                  <span style={{ fontSize: "13px", fontWeight: "600", color: "#0a1f44" }}>
                    {d.count}
                  </span>
                </span>
              </div>
            ))
          )}
        </section>
      </div>
    </div>
  );
}

function countByDepartment(employees) {
  const counts = {};
  employees.forEach((e) => {
    counts[e.departmentName] = (counts[e.departmentName] || 0) + 1;
  });
  return Object.entries(counts)
    .map(([name, count]) => ({ name, count }))
    .sort((a, b) => b.count - a.count || a.name.localeCompare(b.name));
}

function formatRange(start, end) {
  // "T00:00" makes the browser read the date as local time rather than UTC
  const format = (value) =>
    new Date(`${value}T00:00`).toLocaleDateString("en-GB", { day: "numeric", month: "short" });
  return start === end ? format(start) : `${format(start)} – ${format(end)}`;
}

// Simple line icons, drawn on a 24x24 grid
const ICONS = {
  people: "M16 20v-1a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v1M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8M22 20v-1a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75",
  check: "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20M8 12l3 3 5-6",
  calendar: "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2M16 3v4M8 3v4M3 10h18",
  wallet: "M5 6h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2M3 10h18M16 15h2",
};

function Icon({ path }) {
  return (
    <svg
      width="22"
      height="22"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={path} />
    </svg>
  );
}

const bannerStyle = {
  background: "linear-gradient(135deg, #0a1f44 0%, #14315c 100%)",
  borderRadius: "12px",
  padding: "20px 24px",
  marginBottom: "20px",
  color: "#ffffff",
};

const cardGridStyle = {
  display: "grid",
  gridTemplateColumns: "repeat(auto-fit, minmax(200px, 1fr))",
  gap: "16px",
  marginBottom: "20px",
};

const panelStyle = {
  background: "#ffffff",
  borderRadius: "12px",
  padding: "20px 24px",
  boxShadow: "0 2px 8px rgba(0,0,0,0.06)",
};

const cardStyle = {
  ...panelStyle,
  padding: "18px",
  border: "none",
  display: "flex",
  alignItems: "center",
  gap: "14px",
  textAlign: "left",
  fontFamily: "inherit",
  cursor: "pointer",
};

const iconBoxStyle = {
  width: "44px",
  height: "44px",
  borderRadius: "10px",
  display: "flex",
  alignItems: "center",
  justifyContent: "center",
  flexShrink: 0,
};

const cardLabelStyle = { display: "block", fontSize: "12px", color: "#666", marginBottom: "2px" };

const cardValueStyle = { display: "block", fontSize: "24px", fontWeight: "700", color: "#0a1f44" };

const panelGridStyle = {
  display: "grid",
  gridTemplateColumns: "repeat(auto-fit, minmax(340px, 1fr))",
  gap: "16px",
  alignItems: "start",
};

const panelHeaderStyle = {
  display: "flex",
  justifyContent: "space-between",
  alignItems: "center",
  marginBottom: "8px",
};

const panelTitleStyle = { fontSize: "15px", fontWeight: "700", color: "#0a1f44" };

const linkStyle = {
  border: "none",
  background: "transparent",
  color: "#0a1f44",
  fontSize: "13px",
  fontWeight: "600",
  fontFamily: "inherit",
  textDecoration: "underline",
  cursor: "pointer",
};

const rowStyle = {
  display: "flex",
  justifyContent: "space-between",
  alignItems: "center",
  gap: "12px",
  padding: "10px 0",
  borderTop: "1px solid #eee",
};

const mutedStyle = { fontSize: "13px", color: "#666" };

const barRowStyle = {
  display: "grid",
  gridTemplateColumns: "130px 1fr",
  alignItems: "center",
  gap: "12px",
  padding: "8px 0",
};

const barStyle = { height: "12px", background: "#0a1f44", borderRadius: "0 4px 4px 0" };

export default DashboardHome;
