package cm.yowgifter.yow_gifter_backend.repository;

import cm.yowgifter.yow_gifter_backend.domain.Donation;
import cm.yowgifter.yow_gifter_backend.domain.enums.DonationStatus;
import jakarta.persistence.LockModeType; // 🛠️ Ajouté
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DonationRepository extends JpaRepository<Donation, Long>, JpaSpecificationExecutor<Donation> {

    List<Donation> findByDonorIdOrderByCreatedAtDesc(Long donorId);

    Page<Donation> findByStatusOrderByCreatedAtDesc(DonationStatus status, Pageable pageable);

    // Méthode de verrouillage pessimiste (garantit l'ordre séquentiel FIFO)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Donation d WHERE d.id = :id")
    Optional<Donation> findByIdWithLock(@Param("id") Long id);
}