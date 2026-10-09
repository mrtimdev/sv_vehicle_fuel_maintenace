package sv.timdev.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sv.timdev.entity.TruckModel;
import sv.timdev.repository.TruckModelRepository;

@Service @RequiredArgsConstructor
public class TruckModelService {
    private final TruckModelRepository repository;
    public List<TruckModel> getAll() { return repository.findAll(Sort.by("name")); }
    public TruckModel resolve(Long id) {
        return id==null ? null : repository.findById(id).orElseThrow(()->new IllegalArgumentException("Selected model does not exist."));
    }
    @Transactional public TruckModel save(Long id,String name) {
        if(name==null || name.isBlank() || name.trim().length()>100) throw new IllegalArgumentException("Model name is required and must be at most 100 characters.");
        String clean=name.trim();
        var duplicate=repository.findFirstByNameIgnoreCase(clean);
        if(duplicate.isPresent() && !duplicate.get().getId().equals(id)) throw new IllegalArgumentException("This model already exists.");
        TruckModel model=id==null ? new TruckModel() : resolve(id);
        model.setName(clean);return repository.save(model);
    }
}
