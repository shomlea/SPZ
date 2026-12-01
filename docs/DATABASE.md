# SPZ – Local database

The app keeps its data in a local SQLite database (`spz.db`), accessed through Room. The current schema version is **4**.
Imported book files are copied into the app's private storage (`filesDir/books/`); the database only stores their path.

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
| coverPath     | TEXT    | reserved for covers, not used yet                     |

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
- `books` 1 — N `reflections` and `books` 1 — N `notes`. Deleting a book deletes its reflections and notes.
- `daily_progress`, `milestones` and `reminders` are independent tables.

On a fresh install the database gets two sample books and two daily goals of 20 minutes.

### Versions and migrations
| Version | Change                                  | How existing data is kept      |
|---------|-----------------------------------------|--------------------------------|
| 1 → 2   | new columns in `books`                  | database recreated (test data) |
| 2 → 3   | new tables `milestones` and `reminders` | migration `MIGRATION_2_3`      |
| 3 → 4   | new table `notes`                       | migration `MIGRATION_3_4`      |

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
| Library   | books, reflections                | books (import, delete), reflections     |
| Readers   | books, notes                      | books (progress), notes, daily_progress |
| Reminders | reminders                         | reminders                               |