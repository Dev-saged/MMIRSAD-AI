import type { Metadata } from "next";
import "@fontsource-variable/vazirmatn";
import "./globals.css";
export const metadata: Metadata = {
  title: "مرصاد | MIRSAD AI",
  description: "لوحة التخطيط المحلية لمرصاد",
  icons: { icon: "/brand/master.svg" },
};
export default function Layout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="ar" dir="rtl">
      <body>{children}</body>
    </html>
  );
}
