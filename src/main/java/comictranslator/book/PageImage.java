package comictranslator.book;

import java.awt.image.BufferedImage;

/** One page. The key depends only on the file's contents, so saved results survive renaming and moving files. */
public record PageImage(String key, BufferedImage image) {}
