# JARVIS 1.2.0 Galaxy A35 test plan

Target: Samsung Galaxy A35, Android 16 / One UI. This is a manual acceptance checklist. Test with a safe contact and non-sensitive sample data.

## Install and first launch
- [ ] Install the debug APK.
- [ ] Launch JARVIS; confirm it opens without crashing.
- [ ] Check the app version shows 1.2.0.
- [ ] Open AI setup and save an API key; close and reopen the app and confirm AI still works.
- [ ] Confirm old 0.6.x API key migrates automatically if one existed before upgrading.
- [ ] Clear the API key and confirm AI features ask for a key.

## Voice and wake word
- [ ] Test tap-to-speak in English.
- [ ] Test tap-to-speak in Bangla.
- [ ] Test built-in commands: volume up/down, brightness, flashlight, silent/normal mode, Wi-Fi settings.
- [ ] Start Hey JARVIS; confirm persistent microphone notification appears.
- [ ] Say the wake phrase; test the follow-up command.
- [ ] Stop Hey JARVIS; confirm microphone notification disappears.
- [ ] Test after screen lock and after 10–15 minutes idle; record any Samsung battery restrictions.

## Calls and WhatsApp
- [ ] Allow Contacts permission.
- [ ] Ask JARVIS to call a known saved contact; verify name and number in confirmation before confirming.
- [ ] Cancel one call request; confirm no call is placed.
- [ ] Confirm a call only starts after the confirmation button and Phone permission.
- [ ] Prepare a WhatsApp message to a known saved contact; verify recipient and text.
- [ ] Cancel one WhatsApp request.
- [ ] Confirm WhatsApp opens with prefilled text but does not send until you tap Send.

## Camera and visual research
- [ ] Open camera; verify visible LIVE CAMERA ACTIVE indicator.
- [ ] Stop camera; verify preview closes.
- [ ] Capture a non-private object with API key configured; confirm online research begins.
- [ ] Capture a photo without API key configured; verify it remains local until you explicitly request research.
- [ ] Discard the photo and confirm it disappears from the screen.
- [ ] Check API usage/cost after a research test.

## OCR
- [ ] Choose an English screenshot and test Latin OCR.
- [ ] Choose a Bengali printed page/photo; first run downloads language data, then test Bengali + English OCR.
- [ ] Turn off internet and repeat Bengali OCR to confirm cached models work offline.
- [ ] Check the recognized text for accuracy; try clear, copy, and edit.
- [ ] Test a clear, well-lit image before trying angled/low-light images.

## Personal workspace
- [ ] Save, reopen, and delete a note.
- [ ] Schedule a reminder 2 minutes ahead; confirm notification arrives.
- [ ] Cancel a future reminder; confirm it does not fire.
- [ ] Schedule a reminder and reboot the phone; verify it is restored.
- [ ] Create a task plan, complete one step, close/reopen the app, and verify progress persists.
- [ ] Refresh the daily briefing; verify reminders, tasks, and notes appear.
- [ ] Open an installed app using the launcher and voice command.

## Screen awareness and privacy
- [ ] Read screen text only after explicitly enabling JARVIS Accessibility service.
- [ ] Check that password fields are not captured.
- [ ] Disable JARVIS Accessibility service and verify screen awareness stops updating.
- [ ] Review activity history and clear it.
- [ ] Do not test calls/messages on anyone without consent; do not photograph private documents or other people without permission.

## Report problems
For each failure, send:
1. The feature name and exact steps.
2. What you expected.
3. What happened instead (include screenshot/error text if safe).
4. Whether internet was on/off and whether battery saver was enabled.
5. Approximate time of the issue.

Do not send API keys, passwords, private messages, or personal contact details in bug reports.
