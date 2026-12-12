package com.jrock.infinity.dimension;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.Locale;

/**
 * Delete codes: a Written Book whose title or first page starts with the obfuscation code {@code §k}
 * followed by a keyword. Thrown into an Endless Portal that stands OUTSIDE the dimensions of this mod
 * (for example in the overworld), it deletes the dimension that portal leads to.
 *
 * <p>The vanilla book editor strips {@code §}, so these books are made with {@code /give} (see the README).
 */
public final class DeleteCodes {

    public static final String PREFIX = "\u00a7k";
    private static final String[] WORDS = {"delete", "erase", "purge", "destroy", "unmake", "collapse", "oblivion"};

    private DeleteCodes() {}

    public static boolean isDeleteCode(ItemStack stack) {
        if (!stack.is(Items.WRITTEN_BOOK)) return false;
        WrittenBookContent book = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (book == null) return false;
        if (matches(book.title().raw())) return true;
        return !book.pages().isEmpty() && matches(book.pages().get(0).raw().getString());
    }

    private static boolean matches(String text) {
        if (text == null) return false;
        String t = text.stripLeading();
        if (!t.startsWith(PREFIX)) return false;
        t = t.substring(PREFIX.length());
        // allow further formatting codes (\u00a7 + one character) and spaces before the keyword
        while (true) {
            t = t.stripLeading();
            if (t.length() >= 2 && t.charAt(0) == '\u00a7') t = t.substring(2);
            else break;
        }
        t = t.toLowerCase(Locale.ROOT);
        for (String word : WORDS) if (t.startsWith(word)) return true;
        return false;
    }
}
