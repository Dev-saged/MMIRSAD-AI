# MIRSAD «حضور» — design (1.7 → 1.9)

Approved by Sajed on 2026-12-22 after brainstorming (direction C, approach "UI designed for the final experience first, engine fills it").

## Intent
Sajed wants to hand his phone to Mirsad for a whole shift (example: 08:00–15:00 for two days) and have it run his daily activity and his shop accounts by itself, as if it were him: Instagram and Facebook stories, close friends, replies to messages and comments in his style, searching for and contacting real customers, arranging offers and orders on noon / Amazon / Shopify, asking a design AI for product images and publishing them with descriptions, checking his running projects. While it works he talks to it like a live companion («يعطيك العافية يا مرصاد» after an hour of silence → it answers and keeps working; «شو أنجزت؟» → short spoken summary with real numbers it saw). References he named: Instinct (Telegram), Meta Muse, Claude Duet — but on his own phone.

## Goals
- One luxurious, ordered UI (direction C «حضور»): deep indigo, aurora glow, Alexandria type, glass cards, strong animation and interaction. No long scrolling: every screen fits or uses tabs/sheets. One primary button per screen.
- Wake word that really answers, with visible status and reason when stopped.
- One brain, two engines: local and cloud split for speed and accuracy, not fragmented. Models: Gemma 4 (hear, see, think) + Kareem (speak) instead of 8 models; the app picks the best for the phone and offers to delete the rest.
- Live work: event-driven screen stream, an **app atlas** learned over time (screens, elements, positions, outcomes) so known screens execute without asking a model.
- Learns in the background from Sajed's normal phone use (atlas + reply style), without getting in his way; stays on the phone; one switch stops it.
- Shifts: scheduled windows, per-task category and permissions, live companion conversation, achievements ledger, ready templates for many apps.

## Non-goals (now)
- Google Play flavor (postponed by Sajed).
- Unlocking the phone by itself: Sajed unlocks once; Mirsad dims and keeps the screen on until the shift ends.

## Anti-goals
- Eight hours of "running" that is one hour of real work.
- Numbers or claims in summaries that Mirsad did not actually see.
- Fragmented settings or model lists the user cannot tell apart.

## Rules decided by Sajed
- Autonomy default for Sajed: A (full control). Other users choose their own default; every task carries a category and permissions.
- Payment always needs approval; if no answer within 5 minutes it is cancelled and the shift continues.
- Learning mode A: learn from his normal use, in the background, precise and strong, never obstructive.

## Approaches considered
1. UI first, then engine — visible progress, but UI would be reshaped later.
2. Engine first, UI last — smarter sooner, but weeks in the disliked UI.
3. **Chosen (Sajed: "1 and 3 are almost the same, arrange it")**: UI designed around the final experience now, engine slots filled release by release; places whose engine is not ready say so inside the new UI.

## Releases
- **1.7 «حضور»**: new theme and components app-wide; Home (orb, live status, shift card, suggestions), floating glass dock (4 tabs), Settings as three questions with inline switches, Voice in one screen (tabs, one-voice carousel, tone, speed, primary button), wake word status + reasons + spoken acknowledgement, model manager (groups by role: speak / hear-see-think, recommended pick, installed size, delete the rest).
- **1.8 «يرى ويتعلم»**: Gemma 4 as the one local brain (audio + image input), app atlas (screen signatures → known actions), background learning from normal use, local/cloud router by step kind.
- **1.9 «الوردية»**: shifts (window, accounts, task list, permissions), approvals box with 5-minute payment timeout, companion conversation during work, achievements ledger and spoken summary, template library (Instagram stories/replies, Facebook, shop platforms, content publishing).

## Left to the builder
Exact animation curves, component internals, atlas storage schema, router thresholds — following the design-system rules (contrast ≥ 4.5:1, 44 dp targets, reduce-motion respected, RTL first, no emoji).
