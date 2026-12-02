package gr.hua.td2x.seekkerai.api.document.controller;

import gr.hua.td2x.seekkerai.api.document.service.DocumentUploadService;
import gr.hua.td2x.seekkerai.api.document.service.UploadResult;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/documents")
public class DocumentController {

    private final DocumentUploadService uploadService;

    public DocumentController(DocumentUploadService uploadService) {
        this.uploadService = uploadService;
    }

    @PostMapping(
            value = "/upload",
            consumes = "multipart/form-data"
    )
    public ResponseEntity<?> upload(
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) throws IOException {

        UUID userId = UUID.fromString(authentication.getName());

        UploadResult result = uploadService.upload(
                userId,
                file.getOriginalFilename(),
                file.getContentType(),
                file.getInputStream()
        );

        return ResponseEntity
                .status(result.created()
                        ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result);
    }

}