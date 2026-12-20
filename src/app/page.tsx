import Dashboard from "./Dashboard";
import { stat } from "node:fs/promises";
export const dynamic = "force-dynamic";
export default async function Home() {
  const files = await Promise.all(
    [
      "MIRSAD-AI-Release.apk",
      "MMIRSAD-AI.zip",
      "MIRSAD-AI-Release-unsigned.apk",
    ].map(async (name) => ({
      name,
      size: await stat(`public/${name}`)
        .then((f) => f.size)
        .catch(() => 0),
    })),
  );
  return <Dashboard files={files.filter((f) => f.size > 0)} />;
}
