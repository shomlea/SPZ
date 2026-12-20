# SPZ – Local database

The app keeps its data in a local SQLite database (`spz.db`), accessed through Room. The current schema version is **6**.
Imported book files are copied into the app's private storage (`filesDir/books/`); the database only stores their path.
Titles downloaded from Discover are saved in the app's own folder on external storage (`Android/data/com.spzgroup.spz/files/books/` and `.../files/audiobooks/`), which Android also deletes when the app is uninstalled.

## Schema

### books
| Column        | Type    | Notes                                                 |
|---------------|---------|-------------------------------------------------------|
| id            | INTEGER | primary key, auto-generated                           |
| title         | TEXT    | file name without extension when imported             |
| author        | TEXT    | empty for imported books                              |
| mediaType     | TEXT    | `EBOOK` or `AUDIOBOOK`                                |
| format        | TEXT    | `PDF`, `EPUB` or `AUDIO` (empty for the sample books) |
| filePath      | TEXT    | path of the copied file, empty for samples            |
| fileSizeBytes | INTEGER | used to detect duplicates                             |
| position      | INTEGER | PDF page, EPUB chapter or audio position in ms        |
| totalUnits    | INTEGER | number of pages or chapters, or audio length in ms    |
| lastOpenedAt  | INTEGER | time of the last opening, 0 if never opened           |
| coverPath     | TEXT    | cover web address for titles from Discover, else empty |
| missing       | INTEGER | 1 when the file is no longer on the phone              |
| source        | TEXT    | `GUTENBERG`, `LIBRIVOX`, or empty for imported files   |
| sourceId      | TEXT    | Gutenberg book number or Internet Archive identifier   |
| remoteUrl     | TEXT    | where the EPUB was downloaded from (Gutenberg)         |
| downloadId    | INTEGER | Android download bringing the EPUB now, 0 if none      |

For LibriVox audiobooks `position` and `totalUnits` are measured on the whole book:
position 0 is the start of chapter 1 and `totalUnits` is the sum of all chapter lengths.

### chapters (LibriVox audiobooks)
| Column     | Type    | Notes                                              |
|------------|---------|----------------------------------------------------|
| id         | INTEGER | primary key, auto-generated                        |
| bookId     | INTEGER | foreign key → `books.id`, `ON DELETE CASCADE`      |
| number     | INTEGER | 1, 2, 3…                                           |
| title      | TEXT    | chapter title from LibriVox                        |
| remoteUrl  | TEXT    | the MP3 on the Internet Archive, used for streaming |
| filePath   | TEXT    | the downloaded MP3, empty while only online        |
| durationMs | INTEGER | chapter length, 0 if unknown (filled in by the player) |
| downloadId | INTEGER | Android download bringing the MP3 now, 0 if none   |

### reflections
| Column | Type    | Notes                                         |
|--------|---------|-----------------------------------------------|
| id     | INTEGER | primary key, auto-generated                   |
| bookId | INTEGER | foreign key → `books.id`, `ON DELETE CASCADE` |
| text   | TEXT    | the user's takeaway after reading             |
| rating | INTEGER | 1 to 5                                        |

### notes (learning mode)
| Column    | Type    | Notes                                         |
|-----------|---------|-----------------------------------------------|
| id        | INTEGER | primary key, auto-generated                   |
| bookId    | INTEGER | foreign key → `books.id`, `ON DELETE CASCADE` |
| position  | INTEGER | the page (PDF) or chapter (EPUB), from 0      |
| text      | TEXT    | the note                                      |
| createdAt | INTEGER | time the note was written, in ms              |

### daily_progress
| Column           | Type    | Notes                     |
|------------------|---------|---------------------------|
| date             | TEXT    | primary key, `yyyy-MM-dd` |
| readingMinutes   | INTEGER |                           |
| listeningMinutes | INTEGER |                           |

### milestones
| Column           | Type    | Notes                                 |
|------------------|---------|---------------------------------------|
| type             | TEXT    | primary key, `READING` or `LISTENING` |
| dailyGoalMinutes | INTEGER | 0 means no goal                       |

### reminders
| Column  | Type    | Notes                                            |
|---------|---------|--------------------------------------------------|
| id      | INTEGER | primary key, auto-generated                      |
| label   | TEXT    | the notification title                           |
| type    | TEXT    | `READING` or `LISTENING`                         |
| hour    | INTEGER | 0–23                                             |
| minute  | INTEGER | 0–59                                             |
| days    | INTEGER | one bit per day: bit 0 = Monday … bit 6 = Sunday |
| enabled | INTEGER | 1 = on, 0 = off                                  |

### Relations
- `books` 1 — N `reflections`, `books` 1 — N `notes` and `books` 1 — N `chapters`. Deleting a book deletes its reflections, notes and chapters (and the downloaded files).
- `daily_progress`, `milestones` and `reminders` are independent tables.

On a fresh install the database gets two daily goals of 20 minutes.

### Versions and migrations
| Version | Change                                  | How existing data is kept      |
|---------|-----------------------------------------|--------------------------------|
| 1 → 2   | new columns in `books`                  | database recreated (test data) |
| 2 → 3   | new tables `milestones` and `reminders` | migration `MIGRATION_2_3`      |
| 3 → 4   | new table `notes`                       | migration `MIGRATION_3_4`      |
| 4 → 5   | column `books.missing`, sample books removed | migration `MIGRATION_4_5` |
| 5 → 6   | Discover: 4 columns in `books`, new table `chapters` | migration `MIGRATION_5_6` |

## Data flow

```
 Compose screen  ──(button click)──►  ViewModel  ──►  AppRepository  ──►  DAO  ──►  Room / SQLite
       ▲                                  │                                         │
       └────────── StateFlow ◄────────────┴────────────── Flow ◄────────────────────┘
```

1. The user taps a button; the screen calls a ViewModel function.
2. The ViewModel launches a coroutine and calls the repository.
3. The repository calls a DAO, which runs the SQL query.
4. DAO queries return `Flow`, so when a table changes, Room sends the new data back up.
   The ViewModel turns it into a `StateFlow` and the screen redraws on its own.

### Importing a book

```
 "Add book" ──► system file picker ──► LibraryViewModel.importBook(uri)
                                              │
                                              ▼
                                 AppRepository.importBook(uri)
                                   1. copy file → filesDir/books/
                                   2. same title + size exists? → delete copy, DUPLICATE
                                   3. insert row into books (on error: delete copy, FAILED)
```

### Discover (free books and audiobooks)

```
 Discover tab ──► DiscoverViewModel ──► DiscoverRepository ──► CatalogApi (HTTP, JSON)
                                              │                   ├─ gutenberg.org (OPDS feed)      
                                              │                   └─ archive.org (LibriVox)
                                              ▼
                              books (+ chapters for audiobooks)
                                              │
                                              ▼
                     DownloadCenter ──► Android DownloadManager (works in the background,
                                              │                   shows a notification)
                                              ▼
            DownloadReceiver / sync() ──► sets filePath, downloadId = 0
```

- **Books**: a row is added at once (with `downloadId`), so the Library shows the progress.
  When the EPUB arrives, `filePath` is set. A failed or cancelled download removes the row.
- **Audiobooks**: "Play now" adds the book and its chapters without downloading anything;
  the player streams each chapter from `remoteUrl`. "Download for offline" downloads every
  chapter; the player uses `filePath` for the chapters that are on the phone.
- `sync()` runs when a download finishes, every 0.8 s while a screen shows progress,
  and when the app comes back to the foreground (downloads may finish while it is closed).

### Reminders

```
 Save reminder ──► reminders table ──► ReminderScheduler ──► AlarmManager
                                                                  │ (at the chosen time)
                                                                  ▼
                       notification ◄── ReminderReceiver ──► set the next alarm
```

After a phone restart, `BootReceiver` reads the `reminders` table and sets all alarms again.

### Statistics

`ProgressStats` reads all `daily_progress` rows and computes the last 7 days for the chart
and the streak (days in a row with a goal from `milestones` reached).

## Where each table is used
| Screen    | Reads                             | Writes                                  |
|-----------|-----------------------------------|-----------------------------------------|
| Home      | books, daily_progress, milestones | milestones (Edit goals)                 |
| Player    | books (last opened)               | nothing, it opens the last book         |
| Discover  | books, chapters                   | books, chapters (download, play now)    |
| Library   | books, reflections, chapters      | books (import, delete), reflections     |
| Readers   | books, notes, chapters            | books (progress), notes, daily_progress, chapters (lengths) |
| Reminders | reminders                         | reminders                               |