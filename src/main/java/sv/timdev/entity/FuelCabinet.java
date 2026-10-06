package sv.timdev.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.envers.Audited;

@Entity @Audited @Table(name="fuel_cabinets") @Getter @Setter
public class FuelCabinet {
    // Allocated under the station lock; existing cabinet numbers remain stable.
    @Id private Integer id;
    @Column(nullable=false, unique=true, length=120) private String name;
    @Column(length=36) private String imageKey;
    private String imageName;
}
