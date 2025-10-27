package actors;

import akka.actor.AbstractActor;
import akka.actor.Props;
import akka.japi.pf.ReceiveBuilder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

public class ImageInverterActor extends AbstractActor {

    public static Props props() {
        return Props.create(ImageInverterActor.class);
    }

    public static class InvertImage {
        public final File inputFile;
        public final File outputFile;

        public InvertImage(File inputFile, File outputFile) {
            this.inputFile = inputFile;
            this.outputFile = outputFile;
        }
    }

    @Override
    public Receive createReceive() {
        return ReceiveBuilder.create()
                .match(InvertImage.class, msg -> {
                    invertImage(msg.inputFile, msg.outputFile);
                    getSender().tell(msg.outputFile.getName(), getSelf());
                })
                .build();
    }

    private void invertImage(File input, File output) throws IOException {
        BufferedImage image = ImageIO.read(input);
        int width = image.getWidth();
        int height = image.getHeight();

        // Process pixels concurrently using parallel streams
        image.getRaster().getDataBuffer(); // ensure loaded

        image = processParallel(image);

        ImageIO.write(image, "png", output);
    }

    private BufferedImage processParallel(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();

        // Parallelize pixel processing
        java.util.stream.IntStream.range(0, height).parallel().forEach(y -> {
            for (int x = 0; x < width; x++) {
                int rgb = image.getRGB(x, y);

                int a = (rgb >> 24) & 0xff;
                int r = (rgb >> 16) & 0xff;
                int g = (rgb >> 8) & 0xff;
                int b = rgb & 0xff;

                // Inversion rule: R→G, G→B, B→R
                int newR = g;
                int newG = b;
                int newB = r;

                int newRgb = (a << 24) | (newR << 16) | (newG << 8) | newB;
                image.setRGB(x, y, newRgb);
            }
        });
        return image;
    }
}
