import type { ReactNode } from "react";
import "./styles.css";
import "./storefront.css";
import "./market.css";
import { StoreProvider } from "@/components/StoreContext";

export const metadata = {
  title: "ISTAD Market",
  description: "Browse desk essentials, save favorites and track your orders.",
};

export default function Layout({ children }: { children: ReactNode }) {
  return (
    <html lang="en" data-scroll-behavior="smooth">
      <body>
        <StoreProvider>{children}</StoreProvider>
      </body>
    </html>
  );
}
