import { useEffect, useState } from "react";
import { WAKE_UP_EVENT } from "./api";

/**
 * A banner shown while the free demo server is starting. Without it a cold start looks
 * like a page that has frozen, because every figure sits on "..." with no explanation.
 */
function WakingUpNotice() {
  const [waking, setWaking] = useState(false);

  useEffect(() => {
    const onWakeUp = (event) => setWaking(event.detail.waking);
    window.addEventListener(WAKE_UP_EVENT, onWakeUp);
    return () => window.removeEventListener(WAKE_UP_EVENT, onWakeUp);
  }, []);

  if (!waking) return null;

  return (
    <div
      role="status"
      style={{
        background: "#fff8e1",
        border: "1px solid #f0d58c",
        borderRadius: 8,
        padding: "12px 16px",
        marginBottom: 20,
        color: "#5c4813",
        fontSize: 14,
        lineHeight: 1.5,
      }}
    >
      <strong>Starting the demo server.</strong> It is hosted on a free plan that shuts down
      after 15 minutes without visitors, so the first request has to wake it up. This usually
      takes under a minute, and the page fills in by itself.
    </div>
  );
}

export default WakingUpNotice;
