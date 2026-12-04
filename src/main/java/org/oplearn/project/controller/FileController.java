package org.oplearn.project.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.oplearn.project.dto.response.FileResponse;
import org.oplearn.project.dto.response.ResponseGeneral;
import org.oplearn.project.service.impl.S3StorageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import static org.oplearn.project.constants.OpLearnConstants.CommonConstants.CREATED_MESSAGE;
import static org.oplearn.project.constants.OpLearnConstants.CommonConstants.SUCCESS_MESSAGE;

@RestController
@Slf4j
@RequiredArgsConstructor
@RequestMapping("/api/v1/files")
public class FileController {

  private final S3StorageService s3StorageService;

  @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public ResponseGeneral<FileResponse> uploadFile(@RequestParam("file") MultipartFile file) {
    log.info("(uploadFile) filename: {}, size: {}", file.getOriginalFilename(), file.getSize());
    return ResponseGeneral.ofCreated(CREATED_MESSAGE, s3StorageService.uploadFile(file));
  }

  @PostMapping(value = "/upload-multiple", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public ResponseGeneral<List<FileResponse>> uploadMultipleFiles(@RequestParam("files") MultipartFile[] files) {
    log.info("(uploadMultipleFiles) count: {}", files.length);
    return ResponseGeneral.ofCreated(CREATED_MESSAGE, s3StorageService.uploadMultipleFiles(files));
  }

  @DeleteMapping
  public ResponseGeneral<Void> deleteFile(@RequestParam("file_name") String fileName) {
    log.info("(deleteFile) fileName: {}", fileName);
    s3StorageService.deleteImage(fileName);
    return ResponseGeneral.ofSuccess(SUCCESS_MESSAGE);
  }
}
