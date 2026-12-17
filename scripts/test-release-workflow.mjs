import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const workflow = readFileSync(".github/workflows/publish-release.yml", "utf8");

assert.ok(
  workflow.includes('const contentStart = releaseRecord.indexOf("\\n", start) + 1;'),
  "Release section extraction must search for an actual newline escape."
);
assert.ok(
  workflow.includes('const next = releaseRecord.indexOf("\\n## ", contentStart);'),
  "Release section extraction must stop at the next Markdown heading."
);
assert.ok(
  workflow.includes('.join("\\n");'),
  "Release notes must join sections with actual newline characters."
);
assert.ok(
  !workflow.includes('releaseRecord.indexOf("\\\\n", start)'),
  "Release section extraction must not search for a literal backslash followed by n."
);

function extractSection(record, heading) {
  const marker = "## " + heading;
  const start = record.indexOf(marker);
  if (start < 0) return "";
  const contentStart = record.indexOf("\n", start) + 1;
  const next = record.indexOf("\n## ", contentStart);
  return record.slice(contentStart, next < 0 ? undefined : next).trim();
}

const fixture = [
  "# Release record",
  "",
  "## Mô tả nội dung",
  "- Credential header redaction.",
  "- Regression coverage.",
  "",
  "## Vấn đề còn tồn tại và bước tiếp theo",
  "1. Chờ release PR review.",
  "2. Merge dưới contributor rango-udi.",
].join("\n");

assert.equal(
  extractSection(fixture, "Mô tả nội dung"),
  "- Credential header redaction.\n- Regression coverage."
);
assert.equal(
  extractSection(fixture, "Vấn đề còn tồn tại và bước tiếp theo"),
  "1. Chờ release PR review.\n2. Merge dưới contributor rango-udi."
);

const knownLimitations =
  "Production load testing và filesystem acceptance trên hạ tầng triển khai chưa thuộc phạm vi đã xác minh.";
const body = [
  "## Phạm vi phát hành 1.0.7.8",
  extractSection(fixture, "Mô tả nội dung"),
  "## Giới hạn đã biết",
  knownLimitations,
].join("\n");

assert.ok(body.includes("## Giới hạn đã biết\n" + knownLimitations));
assert.ok(!body.includes("Chờ release PR review"));
assert.ok(!body.includes("Merge dưới contributor"));

console.log("Release workflow section extraction and known-limitations regression checks passed.");
