package cm.yowgifter.yow_gifter_backend.repository;

import cm.yowgifter.yow_gifter_backend.domain.Appointment;
import cm.yowgifter.yow_gifter_backend.domain.enums.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    Optional<Appointment> findByConversationId(Long conversationId);

    @Query("SELECT a FROM Appointment a WHERE a.conversation.donor.id = :userId " +
           "OR a.conversation.beneficiary.id = :userId ORDER BY a.scheduledAt DESC")
    List<Appointment> findUserAppointments(@Param("userId") Long userId);

    @Query("SELECT a FROM Appointment a WHERE a.status = :status " +
           "AND a.reminderSent = false " +
           "AND a.scheduledAt > :now " +
           "AND a.scheduledAt < :threshold")
    List<Appointment> findUpcomingForReminder(
            @Param("status") AppointmentStatus status,
            @Param("now") Instant now,
            @Param("threshold") Instant threshold
    );
}