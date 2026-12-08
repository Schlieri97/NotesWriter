import javax.imageio.ImageIO;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/** Creates a Windows ICO from the tracked PNG using only the build JDK. */
public class CreateWindowsIcon {
    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Usage: CreateWindowsIcon <png> <ico>");
        BufferedImage source = ImageIO.read(Path.of(args[0]).toFile());
        if (source == null) throw new IOException("PNG could not be read: " + args[0]);

        int size = 256;
        BufferedImage icon = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        var graphics = icon.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            double scale = (double) size / Math.max(source.getWidth(), source.getHeight());
            int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
            int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
            graphics.drawImage(source, (size - width) / 2, (size - height) / 2, width, height, null);
        } finally {
            graphics.dispose();
        }

        ByteArrayOutputStream png = new ByteArrayOutputStream();
        if (!ImageIO.write(icon, "png", png)) throw new IOException("PNG encoder unavailable");
        byte[] image = png.toByteArray();
        ByteBuffer ico = ByteBuffer.allocate(22 + image.length).order(ByteOrder.LITTLE_ENDIAN);
        ico.putShort((short) 0).putShort((short) 1).putShort((short) 1);
        // ICO represents width and height 256 with zero bytes.
        ico.putInt(0).putShort((short) 1).putShort((short) 32);
        ico.putInt(image.length).putInt(22).put(image);
        Path output = Path.of(args[1]).toAbsolutePath();
        Files.createDirectories(output.getParent());
        Files.write(output, ico.array());
        System.out.println("Windows icon created: " + output);
    }
}
