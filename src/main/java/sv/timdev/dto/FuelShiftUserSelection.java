package sv.timdev.dto;

import java.util.List;
import sv.timdev.entity.User;

/** Safe browser data: never serialize account credentials into the setup page. */
public record FuelShiftUserSelection(Long userId,String username,List<Integer> cabinetNos,boolean allowPhotos) {
    public static FuelShiftUserSelection from(User user) {
        return new FuelShiftUserSelection(user.getId(),user.getUsername(),user.isFuelShiftSetupConfirmed()?user.getFuelCabinetNos().stream().sorted().toList():List.of(),user.isFuelShiftSetupConfirmed() && user.isFuelShiftPhotosAllowed());
    }
}
