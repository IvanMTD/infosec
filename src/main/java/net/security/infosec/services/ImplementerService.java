package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import net.security.infosec.models.dto.ImplementerDataTransferObject;
import net.security.infosec.models.dto.PasswordDTO;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.Role;
import net.security.infosec.models.entity.Task;
import net.security.infosec.repositories.ImplementerRepository;
import org.springframework.security.core.userdetails.ReactiveUserDetailsService;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
public class ImplementerService implements ReactiveUserDetailsService {
    private final ImplementerRepository implementerRepository;
    private final PasswordEncoder encoder;
    private final OrgTreeCache orgTreeCache;

    public Mono<Implementer> saveImplementer(ImplementerDataTransferObject implementerDTO){
        implementerDTO.setPassword(encoder.encode(implementerDTO.getPassword()));
        Implementer implementer = new Implementer(implementerDTO);
        if (implementer.getRole() == null) {
            implementer.setRole(Role.WORKER);
        }
        implementer.setAuthSource("LOCAL");
        return implementerRepository.save(implementer);
    }

    public Mono<Implementer> updateImplementerTask(Implementer implementer, Task task) {
        return implementerRepository.findById(implementer.getId());
    }

    public Mono<Implementer> getUserById(int id) {
        return implementerRepository.findById(id);
    }

    public Mono<Implementer> updateImplementer(ImplementerDataTransferObject implementerDTO) {
        return implementerRepository.findById(implementerDTO.getId()).flatMap(implementer -> {
            implementer.update(implementerDTO);
            if (implementer.getRole() == null) {
                implementer.setRole(Role.WORKER);
            }
            return implementerRepository.save(implementer);
        });
    }

    public Mono<ImplementerDataTransferObject> getUserDtoById(int id) {
        return implementerRepository.findById(id).flatMap(implementer -> Mono.just(new ImplementerDataTransferObject(implementer)));
    }

    @Override
    public Mono<UserDetails> findByUsername(String username) {
        return implementerRepository.findByEmailIgnoreCase(username).map(implementer -> implementer);
    }

    public Mono<Implementer> findByEmail(String email) {
        return implementerRepository.findByEmailIgnoreCase(email);
    }

    public Flux<Implementer> getAll() {
        return implementerRepository.findAll()
                .doOnNext(user -> user.setOrgUnitTitle(orgTreeCache.title(user.getOrgUnitId())));
    }

    public Mono<Void> deleteImplementerById(int id) {
        return implementerRepository.findById(id).flatMap(implementerRepository::delete);
    }

    public Mono<Implementer> setEnabled(int id, boolean enabled) {
        return implementerRepository.findById(id).flatMap(user -> {
            user.setEnabled(enabled);
            return implementerRepository.save(user);
        });
    }

    public Mono<Implementer> updateUserPassword(int userId, PasswordDTO passwordDTO) {
        return implementerRepository.findById(userId).flatMap(implementer -> {
            implementer.setPassword(encoder.encode(passwordDTO.getNewPassword()));
            return implementerRepository.save(implementer);
        });
    }

    public Mono<Implementer> removeTaskFromImplementer(Task originalTask) {
        return implementerRepository.findById(originalTask.getImplementerId());
    }

    public Mono<Implementer> addTaskInImplementer(Task task) {
        return implementerRepository.findById(task.getImplementerId());
    }
}
