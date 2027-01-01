# Chronicle changelog

## v0.10.0

- **Deleting something that repeats asks what should go** (reported 1 January): only this one, this and all later ones, or every one. For repeating events and for repeating tasks, also when you open the event from a reminder or the countdown widget
- **Fixed: a repeating event opened with its end at its start**, and saving it then made it a minute long
- A repeat that ends says until when
- The start and end of an event no longer squeeze their labels with large text
- **Every question and name box follows your look.** Many of them had stock purple buttons, and stayed light in the dark looks

## v0.9.2

- **Swiping a row works every time.** A second swipe on the same row could repeat the first action instead of the one shown, and a row brought back after swiping it away could stay hidden. A shorter swipe is enough now, and a quick swipe is no longer taken for a tap

## v0.9.1

- Double-tap a word in any text box to select it, like everywhere else on the phone. Before, a double tap only moved the cursor

## v0.9.0

- **Deadlines at a time in one tap.** Under a task's Deadline, a new row of times (9:00, 12:00, 15:00, 18:00, 20:00 or Pick time) sets when it is due, and picking a date with Pick asks for the time straight after. Setting a time turns on a reminder at that moment
- **Reminders ring on the minute.** On Android 13 and newer, task and event reminders could arrive up to an hour late because the phone treated them as approximate. Chronicle now uses the calendar exact-alarm permission, so they ring at the time you set
- **Remembers your account.** With several accounts, new events always started in the first one. Now they start in the calendar you used last (Settings, New events, "Last used"), unless you pick a fixed calendar there
- **Widgets stop freezing.** Android only redraws widgets every half hour and no longer tells them when the day changes or a calendar syncs, so "in 5 min", Today and finished events got stuck. The Up next and countdown widgets now redraw at the moments they change: when an event starts or ends, each minute in the last hour before one, and at midnight. These redraws never wake the phone

## v0.8.0

- **Holidays.** Public holidays and well-known days (Thanksgiving, Mother's Day, Easter, bank holidays and more) for the United States, Canada or the United Kingdom now show in the month, day and agenda views as all-day entries, worked out on the phone with no account needed. Chronicle picks your country's set; Settings › Holidays changes it or turns them off. They don't send reminders

## v0.7.4

- Fixed the thin bright horizontal lines across the moving background: the strips of light were drawn overlapping by a pixel, so every strip edge showed. They now meet exactly and fade smoothly

## v0.7.3

- Rows that scroll sideways (chips, filters, tabs) now fade at the edge where there is more, show a small arrow you can tap, and nudge once when first shown, so it is clear there is more to scroll to

## v0.7.2

- More ? buttons: the settings that were not obvious now explain in a line or two what they do and why you might want them

## v0.7.1

- The moving background holds still while Battery Saver is on, so it uses next to no power then. It still changes with what the app is doing

## v0.7.0

- In Tasks the background has a calendar page for each task still to do today; ticking one off stamps a page with a tick and it falls away, and a green tide shows how much of today is done
- The background answers your finger: a tap sends rings out and pops what it lands on, and dragging or scrolling leaves a wake and stirs the scene. Saving, adding, deleting and finishing things send a wave of colour through it, and an error gives a red shudder
- Tasks with a deadline can remind you as often as you like: at the time, 5, 15 or 30 minutes, 1 or 2 hours, a day or a week before (pick as many as you want, or set your own amount), and after it is due a reminder every 15 minutes to 4 hours until you tick it off (quiet from 11 PM to 7 AM). Each reminder has Done and Later buttons, and the open app updates straight away when you use them
- The animated background now has a picture of its own behind everything: calendar pages drifting down. It is faint, so text stays easy to read
- Aqua changes far more through the day: a rose dawn, gold sunrise, turquoise morning, deep azure noon, warm afternoon, orange sunset, violet dusk and a real dark night with the moon shimmering through the water and glowing plankton. Now and then a cloud passes over and the light dims
- Super's space changes with the time of day too: a dark night with brighter stars, a rose dawn, teal morning, cobalt noon and a red and amber sunset
- Opening the app no longer sprays a burst of fast symbols across the background; celebrations are a gentle lift of a few symbols, and only for something you just did

## v0.6.0

- The animated background now follows the month you are looking at: icy blue with snowflakes in January, pink hearts in February, fresh greens and flowers through spring, warm sunshine and fireworks in summer, falling leaves in autumn and festive red with stars in December. Months that have passed look faded, like a memory
- Ticking off a task sends a little burst of ticks and stars up through the background
- Fixed the line under the selected day saying "in 30 days" twice when the day has no tasks

## v0.5.25

- The symbols drifting in the background are smaller and fainter so they no longer crowd text; selected segments and chips are readable in every look (including Super); the warning banner at the top has a solid backing so its text is easy to read

## v0.5.24

- The animated background is now drawn directly on the screen at full sharpness instead of a small picture stretched up, so it is smooth and no longer looks pixelated; the grain over it is much subtler, and long tab names (like Feedback) shrink to fit instead of being cut off

## v0.5.23

- At night the animated background gets a stronger wash, so text stays easy to read on dark scenes

## v0.5.22

- Each app's animated scene now has its own drifting symbols (maths signs in Abacus, notes in Echo, arrows in Wayfinder and so on), and the scene is a little clearer while text stays easy to read
- Animated backgrounds reworked after your report: they are drawn at a higher resolution and smoothly at 24 frames a second without slowing the app down, and no longer show horizontal lines

## v0.5.21

- Every app window now has the animated scene behind it, in the app's own colour (for example orange water in Abacus, green in Pulse, purple in Scribble), following your Aqua, Bliss or Super look and the real sunrise and sunset. Motion Reduced shows a still picture and Off turns it off

## v0.5.20

- Fixed a gap above the keyboard in screens with a bottom tab bar: the tab bar now steps aside while you type, so you can see what you are writing

## v0.5.19

- Removed the Quick add button and turned Today into an icon, so the month and date in the top bar are no longer cut off
- New app icon without a date painted on it. The Wonderdesk Launcher draws today's real date on it

## v0.5.18

- Repeating tasks: daily, weekdays, weekly (pick the days), monthly or yearly, every 1 to 30 of them. A repeating task is never used up: it is ticked off for today and comes back fresh tomorrow
- Checklists inside a task: a "Closing duties" task that repeats every day with its own list, ticked off per day. Tick the last item and the day is done; untick one and it reopens
- Groups: give tasks a group such as Work or Closing duties and switch the Tasks tab between By date and By group
- Tasks with a time can show on the calendar like events: as a box on the day timeline you can tick off, and on the month grid
- Icons on days: tap the star beside the date to put a star, heart or any other icon on a day. Days where every task that came up was finished get a reward icon by themselves (choose it, or turn it off, in Settings). The Tasks tab shows today's progress with a bar
- Tasks of the day now show in the month view's day list with their own tick box and checklist progress, and reminders and the widget follow each repeat

## v0.5.17

- Left and right arrow keys flip the month or day instead of searching through thousands of pages, which could run the app out of memory

## v0.5.16

- New setting: which calendar new events go into

## v0.5.15

- New settings: dim weekend names, and which view Chronicle opens on

## v0.5.14

- Text size and accent colour chosen in Control Room now apply here
- New Rotate with the phone switch in Settings

## v0.5.13

- New settings: first day of the week, 12 or 24 hour clock, default length and default reminder for new events

## v0.5.12

- Loading screens now say what they are doing instead of showing a bare spinner
- Wording tidied so no sentence needs a dash

## v0.5.11

- Alarms & reminders can be switched on now (it was greyed out): task reminders then ring on the exact minute, even in battery saving. Find it in Settings → Permissions and access
- The month name at the top shrinks to fit instead of being cut off ("Novembe…")
- Notices at the top show their whole message instead of cutting it off
- Alarms & reminders can be switched on now (it was greyed out): task reminders then ring on the exact minute, even in battery saving. Find it in Settings → Permissions and access
- The month name at the top shrinks to fit instead of being cut off ("Novembe…")
- Notices at the top show their whole message instead of cutting it off
- Fixed a rare crash from Android's scrolling-screenshot feature

## v0.5.10

- Quick add (⚡ in the toolbar): type an event in plain words, like “Lunch with Sam friday at 1pm for 2 hours” or “Trip 12 Dec all day”. Chronicle shows exactly what it understood (title, day and time) before adding it; “More details” opens the full editor
- The duplicate-reminders banner now says plainly what's wrong: every reminder arrives twice

## v0.5.9

- Lighter on the battery: in the Super look the drifting sparkles settle after a few seconds without a touch (the next tap wakes them), so a screen you're reading no longer redraws 25 times a second

## v0.5.8

- Swiping between months no longer flashes: months you've seen show their events instantly and update in place
- Countdown widget: show the time left as hours only, minutes only, months and days, or sleeps, as well as the earlier styles
- Changing the look in Control Room now restyles this app's widgets straight away, with no refresh or restart

## v0.5.7

- Widgets: choose the title colour in each widget's settings (automatic, white, dark, Aqua blue, Super pink or gold), on top of the background looks

## v0.5.6

- Reminders no longer come back after you swipe them away: Android re-sends calendar reminders after a restart or time change until they're marked delivered, and Chronicle now marks them (and never shows the same one twice)
- Reminders for events that ended while the phone was off are skipped instead of arriving late
- If Google Calendar is still on (so every reminder shows twice), Chronicle says so and takes you to switch it off
- Widgets update by themselves as soon as a calendar changes, the time zone changes or the app updates

## v0.5.5

- Widgets can now match your look: new Bliss blue and Super neon backgrounds, and “Match my Wonderdesk look” follows whatever Control Room is set to

## v0.5.4

- Up next widget: choose which events it shows. Its settings list what's coming in the next month, most frequent first, so you can switch off things like work every day; or hide all repeating events, or whole calendars. They still show in Chronicle itself
- Fixes from a full round of stress testing on every screen

## v0.5.3

- Swipe a task right to complete it, or left to move it to tomorrow
- Tap the tab you're already on to glide back to the top of its list
- Nothing required stays hidden: if Android is blocking something the app needs, a slim banner says what and takes you straight to the switch, and Settings › Permissions and access lists everything with its state

## v0.5.2

- The day view now swipes smoothly between days too, keeping the timeline at the same hour
- Tasks glide into place when you add, finish or reorder them
- Smoother everywhere: new screens, tabs and Settings ease in instead of snapping, and buttons, tabs, chips and switches give a light tap you can feel (following your phone's touch-feedback setting)
- Android's predictive back: the back gesture shows a live preview of where you're going
- Swiping between months is smooth: the next month slides in under your finger and snaps into place, and the arrows animate the same way
- Countdown widget fits any size, down to a 1×1 square with a big number and the event name
- Up next widget shrinks cleanly to small sizes
- Super look: tap sparkles now match Bliss Player: soft glowing sparks with trails, drifting rainbow colours and a faint aurora, instead of big solid circles

## v0.5.1

- Fixed the countdown widget saying “Nothing coming up”: it now reads just the event you picked (or looks ahead a day, a week, a month, a year), works on big synced calendars, and remembers your event even if the calendar is briefly unavailable
- Widgets update in the background, so saving events and tasks no longer makes the app stutter
- Much faster and smoother: the app is now built optimised (the way Play Store apps are), so screens open quicker, scrolling is fluid and the APK is about a quarter of the size
- Screens and lists no longer decode pictures on the main thread, and skip redrawing parts that didn't change

## v0.5.0

- Month view redesigned: only the weeks the month needs, so each day is much taller; events are clear coloured chips that fit more per day; selected day is outlined
- New option: let the calendar fill the screen and tap a day to see its events in a sheet. Start times can show in the month when days are wide enough
- In landscape the month and the day's list sit side by side
- Countdown widget now counts down to the event you choose (a wedding, a trip) or whatever's next, with your own label, colour and style (days, weeks, days + hours). After the event it counts the days since
- New “Count down to this on your home screen” button on every event
- Up next widget settings: how far ahead to look, whether to include tasks, and the background
- Fixed a crash in Agenda with events that span several days
- Works properly in landscape: tabs move to a rail at the side so the content keeps its height, and screens that ran out of room now scroll
- If the app ever crashes it says so next time it opens and offers to send a report (only the error, app version and phone model, with file names and links removed). Turn on automatic sending in Control Room › Wonderdesk
- Lists can no longer crash when two items share a name

## v0.4.0

- Tapping a date no longer jumps back to today
- Month view shows event titles in each day; tap the selected day again to open it, or use the Open day and Add buttons
- New Countdown widget for your next event, ticking live in the last 24 hours
- If the app ever crashes or freezes, a report goes to Control Room so it can be shared and fixed
- App icon art is larger and fills its tile without being cut off

## v0.3.1

- The current-time line updates once a minute and only while Chronicle is on screen
- App icon redrawn so nothing is cut off: round icons fill the space, the rest sit on an Aqua tile
- Smoother and lighter on the battery: the window background no longer animates, tap effects sleep until you tap, and nothing ticks while the app is in the background
- Opening the app no longer waits on Control Room to read the suite look

## v0.3.0

- Reads and writes your phone's calendars, so Google Calendar sync just works
- Month, day and agenda views, jump to any date, countdowns
- Tasks with due dates, reminders and a home screen widget
- .ics import and export
