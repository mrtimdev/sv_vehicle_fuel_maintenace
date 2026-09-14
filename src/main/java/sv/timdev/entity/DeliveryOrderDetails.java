package sv.timdev.entity;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.Setter;

@Embeddable
@Getter
@Setter
public class DeliveryOrderDetails {
    @Column(name = "do_number", length = 100)
    private String number;

    @JsonIgnore
    @Column(name = "do_attachment_key", length = 36)
    private String attachmentKey;

    @Column(name = "do_attachment_name")
    private String attachmentName;

    @Column(name = "do_attachment_size")
    private Long attachmentSize;

    @Column(name = "do_updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "do_updated_by")
    private String updatedBy;

    @Transient
    public boolean isImageAttachment() {
        return sv.timdev.util.DeliveryOrderImage.mediaType(attachmentName) != null;
    }
}
