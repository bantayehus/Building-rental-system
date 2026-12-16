"use client";

import { useEffect } from "react";
import { useRouter } from "next/navigation";
import { homeFor, useAuth } from "@/components/auth";
import { Loading } from "@/components/ui";

/** Sends each user to the right place after sign-in. */
export default function HomeRedirect() {
  const { me, loading } = useAuth();
  const router = useRouter();
  useEffect(() => {
    if (!loading) router.replace(homeFor(me));
  }, [loading, me, router]);
  return <Loading />;
}
