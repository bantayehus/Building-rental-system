"use client";

import { NotificationLog } from "@/components/notification-log";
import { PageHeader } from "@/components/ui";

export default function NotificationsPage() {
  return (
    <>
      <PageHeader title="Emails sent" description="Every email sent to your renters, from the Notifications page or automatically. Set the wording in Settings → Email wording." />
      <NotificationLog />
    </>
  );
}
