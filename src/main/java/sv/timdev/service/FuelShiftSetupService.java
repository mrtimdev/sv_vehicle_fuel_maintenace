package sv.timdev.service;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sv.timdev.dto.*;
import sv.timdev.entity.User;
import sv.timdev.repository.*;
import sv.timdev.enums.FuelShiftStatus;

@Service @RequiredArgsConstructor
public class FuelShiftSetupService {
    private final UserRepository users;
    private final FuelShiftRepository shifts;
    private final FuelShiftStationRepository stations;
    private final AuditLogService audit;
    private final MessageSource messages;
    private final FuelCabinetRepository cabinets;

    @Transactional(readOnly=true)
    public List<User> users() { return users.findAll().stream().sorted(Comparator.comparing(User::getUsername)).toList(); }
    @Transactional(readOnly=true)
    public User user(Long id) { return users.findById(id).orElseThrow(() -> error("fuel_shift.setup.invalid_users")); }
    @Transactional(readOnly=true)
    public List<FuelShiftUserSelection> selections() { return users().stream().map(FuelShiftUserSelection::from).toList(); }

    @Transactional
    public void update(Long userId,List<Integer> selected,boolean allowPhotos,User admin) {
        var request=new FuelShiftSetupRequest();var row=new FuelShiftSetupRequest.Row();
        row.setUserId(userId);row.setCabinetNos(selected);row.setAllowPhotos(allowPhotos);request.setRows(List.of(row));
        updateAll(request,admin);
    }
    @Transactional
    public void updateAll(FuelShiftSetupRequest request,User admin) {
        if (admin.getPermissions().stream().noneMatch(p -> "FUEL_SHIFT_MANAGE".equals(p.getName()))) throw new org.springframework.security.access.AccessDeniedException("Fuel shift management permission is required.");
        stations.lockStation().orElseThrow();
        var rows=request.getRows();
        if(rows==null || rows.isEmpty() || rows.size()>FuelShiftSetupRequest.MAX_USERS) throw error("fuel_shift.setup.invalid_users");
        Set<Long> seen=new HashSet<>();Map<Long,User> selectedUsers=new LinkedHashMap<>();
        Map<Long,TreeSet<Integer>> assignments=new LinkedHashMap<>();
        Set<Integer> available=new HashSet<>(cabinets.findAllByOrderByIdAsc().stream().map(c -> c.getId()).toList());
        // Validate every row first so a rejected selection cannot partly update the list.
        for(var row:rows) {
            if(row==null || row.getUserId()==null || !seen.add(row.getUserId())) throw error("fuel_shift.setup.invalid_users");
            var numbers=row.getCabinetNos()==null?List.<Integer>of():row.getCabinetNos();
            if(numbers.size()>FuelShiftSetupRequest.MAX_CABINETS || numbers.stream().anyMatch(c -> c==null || !available.contains(c))) throw error("fuel_shift.cabinets.invalid");
            TreeSet<Integer> chosen=new TreeSet<>(numbers);User user=user(row.getUserId());
            if(!chosen.equals(user.getFuelCabinetNos()) && shifts.findFirstByOperator_IdAndStatusAndDeletedAtIsNullOrderByIdAsc(user.getId(),FuelShiftStatus.OPEN).isPresent())
                throw new IllegalArgumentException(user.getUsername()+": "+messages.getMessage("fuel_shift.setup.active",null,LocaleContextHolder.getLocale()));
            selectedUsers.put(user.getId(),user);assignments.put(user.getId(),chosen);
        }
        for(var row:rows) {
            User user=selectedUsers.get(row.getUserId());var chosen=assignments.get(row.getUserId());
            String before="confirmed="+user.isFuelShiftSetupConfirmed()+",cabinets="+user.getFuelCabinetNos()+",photos="+user.isFuelShiftPhotosAllowed();
            user.setFuelCabinetNos(chosen);user.setFuelShiftPhotosAllowed(row.isAllowPhotos());user.setFuelShiftSetupConfirmed(true);
            audit.log("UPDATE","UserFuelShiftSetup",user.getId(),before,"confirmed=true,cabinets="+chosen+",photos="+row.isAllowPhotos(),admin.getUsername(),null,null,"Fuel cabinet assignments and meter photo permission updated");
        }
    }
    private IllegalArgumentException error(String key) { return new IllegalArgumentException(messages.getMessage(key,null,LocaleContextHolder.getLocale())); }
}
