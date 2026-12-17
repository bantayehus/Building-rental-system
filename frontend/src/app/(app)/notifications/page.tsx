"use client";

import { NotificationLog } from "@/components/notification-log";
import { PageHeader } from "@/components/ui";

export default function NotificationsPage() {
  return (
    <>
      <PageHeader title="Reminders sent" description="SMS and email reminders sent to renters before rent is due and when it is late. Set the days and wording in Settings → Reminders." />
      <NotificationLog />
    </>
  );
}
