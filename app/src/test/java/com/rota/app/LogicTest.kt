package com.rota.app

import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class LogicTest {
    @Test fun quickParseTime() {
        assertEquals("Fizik çalış" to 20 * 60 + 30, QuickParse.parse("Fizik çalış 20:30"))
        assertEquals("Spor" to 7 * 60, QuickParse.parse("07.00 Spor"))
        assertEquals("Kitap oku" to null, QuickParse.parse("Kitap oku"))
    }

    @Test fun turkishFold() {
        assertEquals("istanbul sise", Fmt.fold("İSTANBUL Şişe"))
        assertTrue(Fmt.fold("Işık").contains(Fmt.fold("isi")))
    }

    @Test fun repeatNext() {
        val fri = LocalDate.of(2026, 11, 27).toEpochDay()
        assertEquals(DayOfWeek.FRIDAY, LocalDate.ofEpochDay(fri).dayOfWeek)
        val t = Task(title = "x", date = fri, repeat = Repeat.WEEKDAYS, subtasks = listOf(Subtask(title = "a", done = true)))
        val n = Store.nextOccurrence(t)!!
        assertEquals(DayOfWeek.MONDAY, LocalDate.ofEpochDay(n.date!!).dayOfWeek)
        assertFalse(n.subtasks.first().done)
        assertNotEquals(t.id, n.id)
        assertEquals(fri + 3, Store.nextOccurrence(t.copy(repeat = Repeat.CUSTOM, repeatEvery = 3))!!.date)
        assertNull(Store.nextOccurrence(t.copy(repeat = Repeat.NONE)))
    }

    @Test fun backupRoundTripAndMerge() {
        val a = RotaData(tasks = listOf(Task(id = "1", title = "eski"), Task(id = "2", title = "b")))
        val b = RotaData(tasks = listOf(Task(id = "1", title = "yeni"), Task(id = "3", title = "c")))
        val text = RJson.encodeToString(RotaData.serializer(), b)
        val p = Backup.parse(text).getOrThrow()
        assertEquals(2, p.data.tasks.size)
        val keep = Backup.merge(a, p.data, Backup.Conflict.MERGE_KEEP)
        assertEquals(3, keep.tasks.size); assertEquals("eski", keep.tasks.first { it.id == "1" }.title)
        val nw = Backup.merge(a, p.data, Backup.Conflict.MERGE_NEW)
        assertEquals("yeni", nw.tasks.first { it.id == "1" }.title)
        assertEquals(2, Backup.merge(a, p.data, Backup.Conflict.REPLACE).tasks.size)
    }

    @Test fun backupRejectsBadFiles() {
        assertTrue(Backup.parse("merhaba").isFailure)
        assertTrue(Backup.parse("""{"foo":1}""").isFailure)
        assertTrue(Backup.parse("""{"format":99,"tasks":[]}""").isFailure)
    }

    @Test fun versionCompare() {
        assertTrue(Updater.newer("1.0.1", "1.0.0")); assertTrue(Updater.newer("1.10", "1.9")); assertFalse(Updater.newer("1.0", "1.0.0"))
    }
}
