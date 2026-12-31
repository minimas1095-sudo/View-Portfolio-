# Plan HUD v2 — Floating Button Linked to Google Tasks

A lightweight Android app that puts a draggable **PLAN** button over your other apps and syncs live with your **Google Tasks** through your private Google Apps Script bridge link.

No bridge link or secret word is stored in this repository — you paste them privately inside the phone app after installing.

## Build the APK on GitHub Actions

1. Create a new GitHub repository (public or private) on branch `main`.
2. Extract this ZIP and upload all **14 files and folders** (make sure `.github/workflows/build-apk.yml` is included; if the web uploader skips `.github`, add it manually with **Add file -> Create new file**).
3. Open **Actions** -> **Build Plan HUD APK** -> wait for the green checkmark (or click **Run workflow**).
4. Under **Artifacts**, download **PlanHUD-v2-debug-apk**, unzip it, and install `app-debug.apk` on your Android phone.

## Connect & Launch on Your Phone

1. Open **Plan HUD**.
2. Paste your private Google Apps Script **Web app URL** (ends in `/exec`) and your **Secret Word**.
3. Tap **Save & Test Connection** — wait until it says **Connected!**.
4. Tap **Allow Display Over Other Apps** and turn on the toggle for **Plan HUD**.
5. Tap **Launch Floating Plan Button**.

Now whenever you ask Gemini in chat to add a **Google Task**, tap your floating **PLAN** orb (or **Sync**) to see it live.
