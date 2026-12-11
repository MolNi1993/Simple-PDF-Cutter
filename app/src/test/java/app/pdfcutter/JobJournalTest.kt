package app.pdfcutter

import app.pdfcutter.work.ItemResult
import app.pdfcutter.work.ItemStatus
import app.pdfcutter.work.JobJournal
import org.junit.Assert.assertEquals
import org.junit.Test

class JobJournalTest {
    @Test fun ergebnisUeberlebtSpeichernUndLaden() {
        val r = ItemResult(ItemStatus.DONE, outputUri = "content://x/doc/1", outputName = "Buch_einseitig.pdf",
            outputLocation = "Download", inPages = 120, outPages = 236)
        val back = JobJournal.resultFromJson(JobJournal.resultToJson(r))
        assertEquals(r, back)
    }

    @Test fun fehlendeFelderWerdenNull() {
        val r = ItemResult(ItemStatus.DONE)
        assertEquals(r, JobJournal.resultFromJson(JobJournal.resultToJson(r)))
    }
}
