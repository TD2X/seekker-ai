package gr.hua.td2x.seekkerai.api.config.upload;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Limits for PDF uploads. Set in application.yaml under "upload:" (defaults apply if missing).
 *
 * @param maxFileSize biggest accepted file, for example 20MB
 */
@ConfigurationProperties(prefix = "upload")
public record UploadProperties(@DefaultValue("20MB") DataSize maxFileSize) {
}
