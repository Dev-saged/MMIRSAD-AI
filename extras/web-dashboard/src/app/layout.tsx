import type { Metadata } from "next";
import "@fontsource-variable/vazirmatn";
import "./globals.css";
export const metadata: Metadata = {
  title: "مرصاد | MIRSAD AI",
  description: "تحميل مرصاد لنظام Android وملفات المصدر وتقرير الاختبارات",
  icons: { icon: "/radar.svg" },
};
export default function Layout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="ar" dir="rtl">
      <body>{children}</body>
    </html>
  );
}
