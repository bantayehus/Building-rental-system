"use client";

import { NotificationLog } from "@/components/notification-log";
import { PageHeader } from "@/components/ui";

export default function PlatformNotificationsPage() {
  return (
    <>
      <PageHeader title="Messages sent" description="Every SMS and email from the system, including subscription reminders to building owners. Configure sending in System settings." />
      <NotificationLog />
    </>
  );
}
