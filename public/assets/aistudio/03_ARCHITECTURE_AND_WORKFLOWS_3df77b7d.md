# Architecture, Execution Contract, and Workflows

## 1. The critical loop

```text
User text / voice
      ↓
Transcript + language normalization
      ↓
Intent & risk classification
      ↓
Planner creates typed multi-step plan
      ↓
Execution coordinator acquires fresh screen snapshot
      ↓
Precondition check → one tool action
      ↓
Wait for accessibility event / state condition
      ↓
Fresh screen snapshot
      ↓
Postcondition verification
      ├── Verified → mark step SUCCESS → next plan step
      ├── Recoverable → bounded retry / re-plan
      ├── Approval required → pause and ask user
      └── Unsafe / inaccessible / failed → stop truthfully
      ↓
Task summary based on verified evidence only
```

## 2. Action and task status are separate

- `DISPATCHED`: Android accepted an action request.
- `OBSERVED`: a new screen or accessibility event was received.
- `VERIFIED`: expected postcondition is present.
- `PARTIAL`: some requested work completed; required criteria remain.
- `FAILED`: the task could not complete.
- `BLOCKED`: policy or Android security prevents the action.
- `NEEDS_CONFIRMATION`: wait for user approval.

Never map `DISPATCHED` directly to task `SUCCESS`.

## 3. Suggested typed plan schema

```json
{
  "taskId": "task-uuid",
  "goal": "Send a WhatsApp message to a uniquely identified contact",
  "language": "ur",
  "riskTier": "EXTERNAL_COMMUNICATION",
  "requiresApproval": true,
  "maxSteps": 18,
  "steps": [
    {
      "stepId": "s1",
      "tool": "OpenApp",
      "args": {"appId": "com.whatsapp"},
      "preconditions": ["app_installed"],
      "postconditions": ["foreground_package=com.whatsapp"],
      "timeoutMs": 10000
    },
    {
      "stepId": "s2",
      "tool": "ReadScreen",
      "args": {"includeVisibleText": true},
      "preconditions": ["foreground_package=com.whatsapp"],
      "postconditions": ["fresh_snapshot_available"],
      "timeoutMs": 5000
    }
  ],
  "successCriteria": [
    "correct_recipient_chat_verified",
    "exact_message_bubble_visible_in_chat"
  ]
}
```

Treat this as an example contract, not an assumption about current source types.

## 4. WhatsApp state machine

```text
START
  ↓
CHECK_APP_INSTALLED
  ↓
OPEN_WHATSAPP → VERIFY_FOREGROUND
  ↓
OBSERVE_CURRENT_SCREEN
  ↓
FIND_NEW_CHAT_OR_SEARCH
  ↓
OPEN_SEARCH → VERIFY_SEARCH_FIELD
  ↓
TYPE_RECIPIENT → VERIFY_QUERY
  ↓
MATCH_CONTACTS
  ├── 0 matches → report / retry search
  ├── >1 ambiguous → ask user to choose
  └── 1 verified match
          ↓
OPEN_CHAT → VERIFY_CHAT_HEADER
          ↓
TYPE_MESSAGE → VERIFY_COMPOSER_TEXT
          ↓
APPROVAL GATE (default)
          ↓
SEND → WAIT FOR NEW BUBBLE
          ↓
VERIFY EXACT BUBBLE IN CORRECT CHAT
          ↓
SUCCESS (only this point)
```

A timeout after tapping Send is an **uncertain outcome**, not permission to tap Send again blindly. First re-read the chat to see whether the message bubble exists; only retry when duplicate risk is ruled out.

## 5. Generic navigation language map

| User phrase | Intent | Expected evidence |
|---|---|---|
| پیچھے جاؤ / back آؤ | Global BACK | previous activity/screen appears |
| ہوم پر جاؤ | Global HOME | launcher/home foreground |
| recent apps دکھاؤ | Global RECENTS | recents UI visible |
| اوپر scroll کرو | Scroll UP | content position changes upward |
| نیچے جاؤ | Scroll DOWN | content position changes downward |
| دائیں/بائیں swipe | Horizontal gesture | target page/tab changes |
| یہ کھولو | Open selected visible element | target screen opens |
| سرچ کرو | Disambiguate web vs in-app search | search result/list becomes visible |

## 6. Suggested module ownership

- `input/`: speech recognition, typed input, language normalization.
- `planner/`: intent, typed plans, task lifecycle, success criteria.
- `runtime/`: step loop, limits, cancellation, retry, checkpointing.
- `accessibility/`: service, node tree, gestures, snapshots, foreground app.
- `tools/`: generic action tools with typed arguments/results.
- `skills/`: WhatsApp, browser search, contacts, settings and other high-level flows.
- `policy/`: risk tiers, approvals, sensitive-screen detection, allowed-app rules.
- `verification/`: postcondition evaluators and evidence records.
- `voice/`: voice state machine, TTS/recognizer coordination.
- `settings/`: category-based navigation and permission status.
- `data/`: repositories, Room migrations, encrypted vault and logs.

This is a target structure. Reuse existing package names where practical rather than moving every file solely for style.

## 7. Reliability metrics

Track only non-sensitive diagnostic metrics:
- task completion rate (verified success only)
- partial/failure/blocked rate
- tool action success vs postcondition success
- time spent per step and timeout rate
- stale node rate
- duplicate-action prevention count
- voice transcription confidence / correction rate
- approval rate and cancellation rate

Do not log raw OTPs, passwords, message bodies, or complete private screen snapshots by default.
