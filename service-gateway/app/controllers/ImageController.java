package controllers;

import actors.ImageInverterActor;
import akka.actor.ActorRef;
import akka.actor.ActorSystem;
import akka.pattern.Patterns;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiResponse;
import io.swagger.annotations.ApiResponses;
import play.libs.Files;
import play.mvc.*;

import javax.inject.Inject;
import java.io.File;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

public class ImageController extends Controller {

    private final ActorSystem actorSystem;
    private final ActorRef imageInverterActor;
    private final File uploadDir = new File("public/uploads");

    @Inject
    public ImageController(ActorSystem actorSystem) {
        this.actorSystem = actorSystem;
        this.imageInverterActor = actorSystem.actorOf(ImageInverterActor.props(), "imageInverterActor");

        if (!uploadDir.exists()) uploadDir.mkdirs();
    }

    @ApiOperation(
            value = "Upload and invert an image",
            notes = "Uploads an image file, processes it asynchronously using Akka to invert colors (R→G, G→B, B→R), and saves it in the inverted images directory."
    )
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Image uploaded and inverted successfully"),
            @ApiResponse(code = 400, message = "Invalid or missing image file"),
            @ApiResponse(code = 500, message = "Internal server error during processing")
    })
    public CompletionStage<Result> upload(Http.Request request) {
        Files.TemporaryFilePart<Files.TemporaryFile> filePart =
                request.body().asMultipartFormData().getFile("image");

        if (filePart == null) {
            return CompletableFuture.completedFuture(badRequest("No image file uploaded."));
        }

        File inputFile = filePart.getRef().path().toFile();
        String outputFileName = "inverted_" + LocalDateTime.now().toString().replace(":", "-") + ".png";
        File outputFile = new File(uploadDir, outputFileName);

        // Send to actor
        return Patterns.ask(imageInverterActor,
                        new ImageInverterActor.InvertImage(inputFile, outputFile),
                        30_000)
                .thenApply(result -> ok("Image inverted and saved as: " + result));
    }

    @ApiOperation(
            value = "Retrieve an inverted image",
            notes = "Fetches the inverted image from the saved directory using the provided filename."
    )
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Image retrieved successfully"),
            @ApiResponse(code = 404, message = "Image not found")
    })
    public Result getImage(String filename) {
        File file = new File(uploadDir, filename);
        if (!file.exists()) {
            return notFound("Image not found");
        }
        return ok(file).as("image/png");
    }
}
