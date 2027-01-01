# SALIK AGENT — UI / UX / NAVIGATION SPECIFICATION

## Visual language
Keep the current Salik Aurora/Glass identity: refined dark navy/indigo gradient, translucent/glass cards, soft lavender/mint/sky accent surfaces, subtle shadows, generous spacing, clean icons, rounded 18–24dp cards, restrained animation, legible headings, strong contrast. Provide equally deliberate light theme. Retain the existing Salik robot/orb as a brand element, not as a replacement for controls. Avoid excessive glow or tiny low-contrast text.

## Primary navigation
Home/Control Center; Chat; Live Voice; Tasks; Agents; Research; Workspace; Automations; Skills; Settings. On phones use a concise bottom navigation for the top 4–5 destinations and More/drawer for secondary destinations. Tablet uses navigation rail and two-pane layouts. Deep links and back stack must be deterministic.

## Home screen arrangement
1. Top: Salik avatar/orb, welcome, current mode, avatar/settings shortcut.
2. Input composer: text, attach, microphone, send, mode selector. Show active listening state clearly.
3. Active task card: goal, stage, step X/Y, current tool, verified/unverified state, stop/pause.
4. Permission/provider health list: status + last checked + repair action. Unknown != healthy.
5. Approvals preview with count and safe review route.
6. Shortcut tiles: Tasks, Agents, Research, Workspace, Automations, Skills.
7. Recent activity from live Flow, with truthful outcome badges.

## Task details
Header includes goal, status, created time, source, risk. Timeline groups Plan, Approval, Execute, Observe, Verify, Recovery. Show raw tool arguments only after redaction and with user-controlled detail expansion. Each step displays target, elapsed time, output, evidence and retry safety. Pause/Resume/Cancel/Retry controls enabled only when state permits.

## Approval screen
Show exactly: action, app/package, recipient/account/target, exact message/content/amount, risk tier, data to be changed, expiry, and why approval is required. Approve/Reject buttons are explicit. Any edited detail creates a new approval. No approval by notification preview or model prose alone.

## Agent Teams
Cards show agent name, specialty, current task, allowed capabilities, budget remaining, status and last result. Actions: inspect, pause, cancel. User can inspect delegation tree and cross-agent dependencies.

## Research
Search plan, source list, source freshness, evidence snippets, contradictions, citations audit, draft report, export. Clearly distinguish web sources from user files and inference.

## Workspace
Project list, search, folder tree, artifact grid/list toggle, previews, version timeline, export, integrity status. File operation confirmations for overwrite/delete.

## Automations
Workflow builder with trigger, conditions, ordered steps, approval requirements, retry/deadline, test/dry-run, run history, pause/enable. Display timezone and next-run caveats.

## Settings details
Each category has overview + section-specific controls. Use sub-navigation rather than one scrolling mega-form. Save per section with explicit Saving/Saved/Failed state. API-key screens mask content and require re-authentication for reveal/delete. Permission screens explain why each permission is needed and link to Android Settings. User can revoke any skill/tool scope.

## Responsive and accessibility
360dp minimum design target; tablets landscape; dynamic font scales; TalkBack semantics; keyboard focus; 48dp touch targets; avoid fixed heights for variable-language text; proper Urdu RTL and punctuation; Hindi Devanagari; English LTR; localization resource completeness; test dark/light, high font size, screen reader and low-memory device.

## States
Every screen defines loading, empty, permission-denied, offline, partial data, error, retry, and success. Do not hide errors in logs only. Progress is stage/step-based; use indeterminate progress for unknown duration rather than invent a percentage.
