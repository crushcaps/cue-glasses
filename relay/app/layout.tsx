import type { ReactNode } from "react";

export const metadata = {
  title: "Cue Glasses Relay",
  description: "Personal relay between Cue Glasses and Cue.",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body
        style={{
          margin: 0,
          fontFamily:
            "ui-sans-serif, system-ui, -apple-system, Segoe UI, sans-serif",
          background: "#0b0d10",
          color: "#e8edf2",
        }}
      >
        {children}
      </body>
    </html>
  );
}
