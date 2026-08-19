package net.security.infosec.models.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class FileDownload {
    private byte[] content;
    private String filename;
    private String contentType;
}
