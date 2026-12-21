import Release from "./Release";
import { createReadStream } from "node:fs";
import { stat } from "node:fs/promises";
import { createHash } from "node:crypto";
export const dynamic = "force-dynamic";
export default async function Home() {
  const files = await Promise.all(
    ["MIRSAD-AI-FULL-SOURCE.zip", "MIRSAD-AI-Release.apk", "MIRSAD-AI-ACCEPTANCE-REPORT.md"].map(async name => {
      const path = `public/${name}`;
      const size = await stat(path).then(f => f.size).catch(() => 0);
      const hash = createHash("sha256");
      if (size) for await (const chunk of createReadStream(path)) hash.update(chunk);
      return { name, size, sha:hash.digest('hex') };
    }),
  );
  return <Release files={files.filter(f => f.size > 0)} />;
}
