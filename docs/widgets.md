# Widget gallery

[Home](../README.md) · [Install](setup.md) · [Credits and limits](#credits-and-limits) · [Activity and shortcuts](#activity-and-shortcuts)

All 15 widgets share one connection to your Mac. These previews use sample data. Sizes are columns × rows. Your launcher determines the exact space available.

## Recommended layout

<p align="center">
  <img src="images/home.png" width="384" alt="A full-width Codex credit balance, two limit meters and a seven-day chart above six recent threads.">
</p>

Open **T3 Widgets** and tap **Add** beside the first two previews. Hold each widget and drag its edges to fill four or five columns.

- **Usage & credits** goes across the top. Two rows fit the Codex balance and two provider meters. At 280 × 228 dp or larger, a chart shows completed runs on each of the last seven days. Today is on the right. The bars count runs, and credits are shown separately.
- **Recent threads** goes below it. The newest update comes first, across all statuses. At 250 × 244 dp or larger, each title gets its own line with the status underneath and the age at the right. Scroll through up to eight threads on Android 12 or later. On earlier versions, stretch the widget vertically to show more rows. Tap any row to open the thread.
- **Needs input** means an agent has asked a question. **Approval** means a request is waiting for review. Finished, queued, cancelled, interrupted and failed threads stay in the list.

For a smaller layout, use a two-row Usage widget and give the extra height to the thread list. **More widgets** includes a standalone credit balance, the weekly chart and a breakdown by model.

## Credits and limits

<p align="center">
  <img src="../app/src/main/res/drawable-xxhdpi/preview_usage.png" width="54%" alt="Usage and credits with two limits and seven days of activity">
  &nbsp;
  <img src="../app/src/main/res/drawable-xxhdpi/preview_credits.png" width="30%" alt="Codex credits balance">
</p>

**Usage & credits** and **Codex credits · 2 × 2** show the balance for the Mac’s default Codex CLI account, rounded to two decimal places. A dash means the balance is unavailable. A zero means the account has no credits left. Tap the balance to open Usage in T3 Code.

The bridge checks the balance about once a minute while connected if the gallery is open or Usage & credits, Dashboard or Codex credits is pinned. Refresh requests within ten seconds reuse the previous reading. If the CLI times out, the widget may show **Saved** for up to ten minutes.

**Usage & credits** shows the default Codex and Claude accounts separately. Each meter shows the percentage remaining in the tighter of the session and weekly limits. White changes to amber at 20% remaining and red at 5%. Ties use the later reset. Times follow the phone's time zone. Tap a bar for the [T3 Code Usage view](https://github.com/pingdotgg/t3code/blob/main/docs/user/usage.md), including shared accounts.

Codex limits come from the same CLI request as the balance. The bridge uses T3’s default account cache for Claude and as a fallback for Codex. Readings over 15 minutes old show **Saved** with the time checked. Expired or day-old readings are omitted. Refreshing asks for the latest available snapshot without forcing a provider login.

## Dashboard and Agent

<p align="center">
  <img src="images/limits.png" width="46%" alt="Expanded Dashboard with Codex and Claude limits">
  &nbsp;
  <img src="images/home-idle.png" width="40%" alt="Dashboard above Agent and a narrow Recent threads list">
</p>

For a side-by-side layout, open **More widgets** and add **Agent**. It and **Recent threads** start at 2 × 3 on Android 12 or later. Give Agent a third column on a five-column grid. Narrow thread lists stack the status below the title and may hide the age.

- **Dashboard** opens the latest thread waiting for an answer or approval, then an active thread, then **New chat**. Tap **Running** to jump to an active or queued thread. **Done today** counts successful runs since midnight on the Mac. At 286 × 252 dp or larger with standard text size, Dashboard also shows both provider limits.
- **Agent** follows the most recently active running thread, then a waiting or queued run, then a result for up to 15 minutes after completion. Scroll through replies and grouped activity on Android 12 or later. Android 8–11 shows the latest text. When idle, a tall widget can show weekly completions and median runtime.

Pinning Agent enables assistant text on your home screen. The gallery always shows sample replies. [What the phone receives](setup.md#privacy)

## Activity and shortcuts

Tap a preview for a closer look. Thread lists exclude archived and deleted chats, side chats and subagents. Completion totals include archived work and use the Mac's calendar days.

| Preview | Widget | Use it to… |
| --- | --- | --- |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_inbox.png" width="260" alt="Approval with a review button"> | **Needs you** <br>4 × 3 | Review approvals and questions and see how long each has waited. |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_running.png" width="260" alt="Two active threads with model and tool activity"> | **In progress** <br>4 × 3 | Check active and queued work, run age, model and tool activity. |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_finished.png" width="260" alt="Three successful threads and their completion times"> | **Finished threads** <br>4 × 2 | Reopen up to five successful threads, newest completion first. A new run or pending request removes a thread from this list. |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_overview.png" width="260" alt="Running, needs you and done today counts"> | **Overview** <br>4 × 2 | Check three counts and open a pending request. |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_workspace.png" width="260" alt="A full workspace summary with threads, counts, weekly activity and New chat"> | **Workspace** <br>4 × 4 | Combine priority requests, active or recent threads, today's results and a weekly chart in one widget. |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_week.png" width="260" alt="Daily completion bars for seven days"> | **This week** <br>4 × 2 | Compare the past seven days of completed runs with the previous seven. |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_models.png" width="260" alt="Share of completed runs by model"> | **Model activity** <br>4 × 3 | See the most-used models by share of completed runs and the seven-day median runtime. |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_actions.png" width="260" alt="Four quick actions"> | **Quick actions** <br>4 × 2 | Start a chat, resume the last thread, check limits or open T3 Code. |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_resume.png" width="125" alt="Latest thread shortcut"> | **Resume** <br>2 × 2 | Return to the latest thread. |
| <img src="../app/src/main/res/drawable-xxhdpi/preview_newchat.png" width="68" alt="New chat shortcut"> | **New chat** <br>1 × 1 | Start a conversation without any background refresh. |
