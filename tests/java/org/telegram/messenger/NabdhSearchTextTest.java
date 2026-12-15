package org.telegram.messenger;

public final class NabdhSearchTextTest {
    private static void check(boolean passed, String description) {
        if (!passed) throw new AssertionError(description);
    }

    public static void main(String[] args) {
        check(NabdhSearchText.wordStartsWith("مُحَمَّد أَحْمَد;;;ahmed", "احمد"), "Arabic diacritics and Alef");
        check(NabdhSearchText.wordStartsWith("عَلَى — كریم", "علي"), "Arabic Yeh variants");
        check(NabdhSearchText.contains("الفـاتورة ۱۲٣.PDF", "الفاتورة 123.pdf"), "Tatweel, digits and extension");
        check(NabdhSearchText.contains("invoice-2026.PDF", "PDF"), "Latin suffix");
        check(!NabdhSearchText.wordStartsWith("إبراهيم;;;employee", "employee"), "Username metadata");
        check(!NabdhSearchText.contains("attachment", "\u064e"), "Empty normalized search");
        check(!NabdhSearchText.wordStartsWith(null, "ا"), "Missing value");
        check(!NabdhSearchText.wordStartsWith("تأمين", "امين"), "Word boundary");
        System.out.println("PASS: Arabic and Latin local search normalization");
    }
}
