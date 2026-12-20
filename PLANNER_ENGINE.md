# Supported grammar

Planner.parse accepts a bounded single instruction. Open + one of WhatsApp, Chrome, YouTube, Settings, Maps, Calendar (Arabic names in Target); search for + 1–120 query characters; search WhatsApp for + 1–60 characters. Arabic equivalents include افتح واتساب، ابحث عن ...، ابحث في واتساب عن ... . Unknown targets are blocked; query tails are literal data, not action lists. The sealed Action hierarchy is internal, not a JSON endpoint. No general NLU or free-form planning.

Sequences.parse adds up to five different opens joined with ثم, وبعدين, then or and then. Search tails remain literal. Examples: دور على الطقس; افتح المتصفح وابحث عن الطقس; افتح WhatsApp وابحث عن مثال. Control and format characters are rejected. Sequences.proposed accepts only comma-separated uppercase Target identifiers; malformed, duplicate or unknown entries reject the whole output. Model proposals become local launch previews, never execution instructions.
