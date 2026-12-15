package org.telegram.ui.Components;

import java.util.List;
import java.util.Map;
import java.util.Arrays;

public final class NabdhAiNoteLogicTest {
    private static void require(boolean pass, String test) {
        if (!pass) throw new AssertionError(test);
    }

    public static void main(String[] args) {
        String source = "قررت شراء دفتر جديد.\nSend the budget tomorrow.";
        var output = NabdhAiNoteLogic.grounded(source,
                "Buy a notebook\tقررت شراء دفتر جديد.\n"
                        + "Invent owner\tAli owns the project\n"
                        + "Send budget\tSend the budget tomorrow.\n"
                        + "Duplicate\tSend the budget tomorrow.");
        require(output.size() == 2, "reject fabricated and duplicate quotations");
        require(output.get(0).quote().equals("قررت شراء دفتر جديد."), "retain exact Arabic quote");
        require(NabdhAiNoteLogic.grounded(source, "task\tدفتر").isEmpty(), "reject trivial matches");
        require(NabdhAiNoteLogic.prompt(NabdhAiNoteLogic.Task.REWRITE, NabdhAiNoteLogic.Language.URDU, source)
                .contains("output language URDU"), "output language independent from source");

        Map<String, Integer> vocab = Map.of("[CLS]", 101, "[SEP]", 102, "[UNK]", 100,
                "Ab", 10, "##c", 11, "!", 12, "دفتر", 13, "字", 14);
        require(Arrays.equals(NabdhAiNoteLogic.wordPieces("Abc! دفتر字", vocab),
                new long[]{101, 10, 11, 12, 13, 14, 102}), "cased multilingual WordPiece");
        require(Arrays.equals(NabdhAiNoteLogic.wordPieces("abc?", vocab),
                new long[]{101, 100, 100, 102}), "reject partial word segmentation");
        require(NabdhAiNoteLogic.wordPieces("Abc ".repeat(100), vocab).length == 128,
                "limit token window with final separator");
        List<String> text = List.of("قطار", "budget approved");
        float[] vector = new float[NabdhAiNoteLogic.DIMENSIONS];
        float[] vectors = new float[vector.length * 2];
        vector[0] = vectors[0] = vectors[vector.length + 1] = 1;
        require(NabdhAiNoteLogic.rank("railway", text, vectors, vector).equals(List.of(0)),
                "rank semantic evidence without matching keywords");
        require(NabdhAiNoteLogic.rank("budget", text, null, null).equals(List.of(1)), "keyword fallback");
        vector[0] = Float.NaN;
        require(NabdhAiNoteLogic.rank("railway", text, vectors, vector).isEmpty(), "invalid query vector fails closed");
        System.out.println("PASS: grounding, independent language, WordPiece and local ranking contracts");
    }
}
