"use client";

import { useAuth } from "@/components/auth";
import { DynamicForm } from "@/components/form";
import { useToast } from "@/components/toast";
import { DetailList, PageHeader } from "@/components/ui";
import { ThemeToggle } from "@/components/theme-toggle";
import { ApiError, apiPost } from "@/lib/api";
import { humanize } from "@/lib/format";

export default function AccountPage() {
  const { me } = useAuth();
  const toast = useToast();
  if (!me) return null;
  return (
    <>
      <PageHeader title="My account" />
      <div className="grid gap-6 lg:grid-cols-2">
        <div className="card p-5">
          <h2 className="mb-4 font-semibold">Profile</h2>
          <DetailList items={[["Name", me.user.fullName], ["Phone (login)", me.user.phone], ["Email", me.user.email], ["Role", humanize(me.user.role)], ["Organization", me.organization?.name ?? "—"]]} />
          <div className="mt-6 flex items-center gap-3">
            <span className="text-sm">Appearance</span>
            <ThemeToggle />
          </div>
        </div>
        <div className="card p-5">
          <h2 className="mb-4 font-semibold">Change password</h2>
          <DynamicForm
            fields={[
              { name: "currentPassword", label: "Current password", type: "password", required: true, full: true },
              { name: "newPassword", label: "New password", type: "password", required: true, full: true, help: "At least 8 characters" },
              { name: "confirm", label: "Repeat new password", type: "password", required: true, full: true },
            ]}
            submitLabel="Change password"
            onSubmit={async (v) => {
              if (v.newPassword !== v.confirm) throw new ApiError(400, "MISMATCH", "The new passwords do not match", { confirm: "Does not match" });
              await apiPost("/me/password", { currentPassword: v.currentPassword, newPassword: v.newPassword });
              toast.success("Password changed");
            }}
          />
        </div>
      </div>
    </>
  );
}
