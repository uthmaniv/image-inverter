// app/services/ImageInverterService.java
package services;

import akka.actor.ActorSystem;
import akka.stream.Materializer;
import akka.stream.javadsl.Source;
import scala.concurrent.ExecutionContext;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

public class ImageInverterService {

    private final ActorSystem actorSystem;
    private final Materializer materializer;
    private final ExecutionContext executionContext;
    private final File imageDirectory;

    public ImageInverterService(ActorSystem actorSystem,
                                Materializer materializer,
                                ExecutionContext executionContext) {
        this.actorSystem = actorSystem;
        this.materializer = materializer;
        this.executionContext = executionContext;

        this.imageDirectory = new File("public/images/inverted");
        if (!imageDirectory.exists()) {
            imageDirectory.mkdirs();
        }
    }

    /**
     * Invert image colors using Akka Streams for parallelism
     * Red -> Green, Green -> Blue, Blue -> Red
     */
    public CompletionStage<String> invertImage(File uploadedFile, String filename) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // Read the original image
                BufferedImage originalImage = ImageIO.read(uploadedFile);

                if (originalImage == null) {
                    throw new IllegalArgumentException("Invalid image file");
                }

                // Create a new image with the same dimensions
                BufferedImage invertedImage = new BufferedImage(
                        originalImage.getWidth(),
                        originalImage.getHeight(),
                        BufferedImage.TYPE_INT_RGB
                );

                // Process pixels in parallel using Akka Streams
                processImagePixels(originalImage, invertedImage);

                // Generate unique filename
                String fileId = UUID.randomUUID().toString();
                String outputFilename = fileId + "-" + filename;
                File outputFile = new File(imageDirectory, outputFilename);

                // Save the inverted image
                String format = getImageFormat(filename);
                ImageIO.write(invertedImage, format, outputFile);

                return outputFilename;

            } catch (Exception e) {
                throw new RuntimeException("Failed to process image: " + e.getMessage(), e);
            }
        }, executionContext);
    }

    /**
     * Process image pixels in parallel using Akka Streams
     */
    private void processImagePixels(BufferedImage originalImage, BufferedImage invertedImage) {
        int height = originalImage.getHeight();

        // Create a stream of row indices and process them in parallel
        Source.range(0, height - 1)
                .mapAsync(Runtime.getRuntime().availableProcessors(), row -> {
                    return CompletableFuture.supplyAsync(() -> {
                        processImageRow(originalImage, invertedImage, row);
                        return row;
                    }, executionContext);
                })
                .run(materializer);
    }

    /**
     * Process a single row of the image
     */
    private void processImageRow(BufferedImage originalImage, BufferedImage invertedImage, int y) {
        int width = originalImage.getWidth();
        for (int x = 0; x < width; x++) {
            int rgb = originalImage.getRGB(x, y);
            int invertedRgb = invertPixelColor(rgb);
            invertedImage.setRGB(x, y, invertedRgb);
        }
    }

    /**
     * Invert individual pixel color
     * Red -> Green, Green -> Blue, Blue -> Red
     */
    private int invertPixelColor(int rgb) {
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;

        // Apply color transformation
        int newRed = green;   // Green becomes Red
        int newGreen = blue;  // Blue becomes Green  
        int newBlue = red;    // Red becomes Blue

        return (newRed << 16) | (newGreen << 8) | newBlue;
    }

    /**
     * Get image format from filename
     */
    private String getImageFormat(String filename) {
        if (filename == null) {
            return "png";
        }

        String extension = filename.toLowerCase();
        if (extension.endsWith(".jpg") || extension.endsWith(".jpeg")) {
            return "jpeg";
        } else if (extension.endsWith(".gif")) {
            return "gif";
        } else if (extension.endsWith(".bmp")) {
            return "bmp";
        } else {
            return "png";
        }
    }

    /**
     * Get inverted image file
     */
    public File getInvertedImage(String filename) {
        File file = new File(imageDirectory, filename);
        return (file.exists() && file.isFile()) ? file : null;
    }

    /**
     * Check if file is a valid image
     */
    public boolean isValidImageFile(String filename) {
        if (filename == null) return false;

        String lowerCase = filename.toLowerCase();
        return lowerCase.endsWith(".jpg") ||
                lowerCase.endsWith(".jpeg") ||
                lowerCase.endsWith(".png") ||
                lowerCase.endsWith(".gif") ||
                lowerCase.endsWith(".bmp");
    }

}