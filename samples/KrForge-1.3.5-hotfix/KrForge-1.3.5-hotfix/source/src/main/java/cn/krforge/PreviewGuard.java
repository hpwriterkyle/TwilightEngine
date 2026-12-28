package cn.krforge;
import java.util.Objects;
/** A candidate can only commit against the exact inputs shown when it was generated. */
public record PreviewGuard<T>(T equipment,T material,T target) {
 public boolean matches(T currentEquipment,T currentMaterial,T currentTarget){return Objects.equals(equipment,currentEquipment)&&Objects.equals(material,currentMaterial)&&Objects.equals(target,currentTarget);}
}
