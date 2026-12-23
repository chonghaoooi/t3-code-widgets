# Widget gallery

[Home](../README.md) · [Install](setup.md) · [Credits and limits](#credits-and-limits) · [Activity and shortcuts](#activity-and-shortcuts)

These 14 widgets use the same connection to your Mac. All previews use sample data. Sizes are columns × rows. Your launcher determines the exact space available.

## A five-column home screen

<p align="center">
  <img src="images/home.png" width="46%" alt="While running, Dashboard shows an approval above the current agent reply and eight recent threads.">
  &nbsp;
  <img src="images/home-idle.png" width="46%" alt="When idle, Dashboard offers New chat and Agent shows seven days of completed runs and median runtime.">
</p>

Add each widget separately from **T3 Widgets**. Put **Dashboard** across the top at **5 × 2**. Below it, use **Agent** at **3 × 4** and **Recent threads** at **2 × 4**. On Android 12 and later, the two lower widgets start at 2 × 3. Hold and drag their edges to resize. A four-column screen fits them side by side at two columns each.

- **Dashboard** opens the latest thread waiting on a question or approval. With no requests it opens an active thread, then offers **New chat** when idle. If several threads need attention the header shows a count. Tap **Running** for the first active or queued thread. **Done today** counts successful runs since midnight on the Mac.
- **Agent** follows the most recently active running thread, then a waiting or queued run, then a result for up to 15 minutes after completion. Widen it to see the model. Scroll back through replies and grouped activity on Android 12 or later. Android 8–11 shows the latest text. Tap to open the full conversation. When idle, the 3 × 4 layout can show a week of completions, median runtime and a new chat shortcut.
- **Recent threads** lists each thread once, newest update first, across all statuses. Narrow layouts stack status and age below the title and can hide the age. Resize vertically for up to eight threads. **Needs input** means the agent has a question. **Approval** means there's a request to review.

Pinning Agent enables assistant text on your home screen. The in-app gallery always shows sample replies. [What the phone receives](setup.md#privacy)

## Credits and limits

<p align="center">
  <img src="images/limits.png" width="54%" alt="Dashboard with Codex and Claude usage bars and reset times">
  &nbsp;
  <img src="../app/src/main/res/drawable-xxhdpi/preview_credits.png" width="30%" alt="Codex credits balance">
</p>

**Codex credits · 2 × 2** shows the available balance for the Mac's default Codex CLI account rounded to two decimal places. A missing balance means unavailable. Reset credits and session or weekly limits are separate. Tap the balance to open Usage in T3 Code.

The bridge checks the balance about once a minute while connected and the gallery is open or either Dashboard or Codex credits is pinned. Refresh requests within ten seconds reuse the previous reading. If the CLI times out, the widget may show **Saved** for up to ten minutes.

**Dashboard · expanded** shows default Codex and Claude account limits at about three rows tall, with a minimum of 286 × 252 dp at standard text size. Each bar shows whichever window has less remaining, session or weekly. Ties use the later reset. Times follow the phone's time zone. Tap a bar for the [T3 Code Usage view](https://github.com/pingdotgg/t3code/blob/main/docs/user/usage.md), including shared accounts. The widget keeps accounts separate.

Codex limits come from the same CLI request as the balance. The bridge uses T3’s default account cache for Claude and as a fallback for Codex. Readings over 15 minutes old show **Saved** with the time checked. Expired or day-old readings are omitted. Refreshing asks for the latest available snapshot without forcing a provider login.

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
