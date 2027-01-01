import { NextResponse } from "next/server";
import { IAM_ISSUER } from "@/lib/iam-auth";

export function GET() {
  return NextResponse.redirect(new URL("/account", IAM_ISSUER));
}
