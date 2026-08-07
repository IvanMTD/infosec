package net.security.infosec.models.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RssItem {
    private String title;
    private String link;
    private String description;
    private String pubDate;
}
