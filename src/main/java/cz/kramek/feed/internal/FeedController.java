package cz.kramek.feed.internal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class FeedController {
    private final FeedProperties props;

    FeedController(FeedProperties props) { this.props = props; }

    @GetMapping(value = "/feeds/heureka.xml", produces = "application/xml;charset=UTF-8")
    ResponseEntity<Resource> heureka() throws IOException {
        Path file = props.file();
        if (!Files.exists(file)) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();   // just started
        return ResponseEntity.ok()
            .lastModified(Files.getLastModifiedTime(file).toInstant())
            .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
            .body(new FileSystemResource(file));
    }
}
