package com.clinic.backend.service;

import com.clinic.backend.dto.*;
import com.clinic.backend.entity.Doctor;
import com.clinic.backend.repository.AppointmentRepository;
import com.clinic.backend.repository.DoctorRepository;
import com.clinic.backend.repository.QueueRepository;
import com.clinic.backend.security.JwtService;
import com.clinic.backend.security.Role;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class DoctorService {

    public record DoctorLogin(String token, Long doctorId, String name, String email) {}
    public record PublicDoctor(Long id, String name, String specialty, boolean isLive) {}

    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final QueueRepository queueRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;

    public DoctorService(DoctorRepository doctorRepository,
                         AppointmentRepository appointmentRepository,
                         QueueRepository queueRepository,
                         PasswordEncoder passwordEncoder,
                         JwtService jwtService,
                         Clock clock) {
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.queueRepository = queueRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    public String registerDoctor(String name, String email, String password,
                                 String specialty, String phone) {
        if (doctorRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }
        if (password == null || password.length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters");
        }
        Doctor doctor = new Doctor();
        doctor.setName(name);
        doctor.setEmail(email);
        doctor.setPassword(passwordEncoder.encode(password));
        doctor.setSpecialty(specialty);
        doctor.setPhone(phone);
        doctor.setCreatedAt(LocalDateTime.now(clock));
        doctorRepository.save(doctor);
        return "Doctor Registered Successfully";
    }

    public DoctorLogin loginDoctor(String email, String password) {
        Doctor doctor = doctorRepository.findByEmail(email)
                .filter(d -> password != null && passwordEncoder.matches(password, d.getPassword()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        return new DoctorLogin(
                jwtService.generate(doctor.getId(), Role.DOCTOR, doctor.getEmail()),
                doctor.getId(), doctor.getName(), doctor.getEmail());
    }

    public List<PublicDoctor> listPublic() {
        return doctorRepository.findAll().stream()
                .map(d -> new PublicDoctor(d.getId(), d.getName(), d.getSpecialty(),
                        Boolean.TRUE.equals(d.getIsLive())))
                .toList();
    }

    @Transactional
    public boolean toggleLive(Long doctorId) {
        Doctor doctor = doctor(doctorId);
        boolean live = !Boolean.TRUE.equals(doctor.getIsLive());
        doctor.setIsLive(live);
        doctorRepository.save(doctor);
        return live;
    }

    public DashboardResponse getDashboardStats(Long doctorId) {
        LocalDate today = LocalDate.now(clock);
        DashboardResponse response = new DashboardResponse(
                appointmentRepository.countByDoctorId(doctorId),
                appointments(doctorId, "PENDING"),
                appointments(doctorId, "ACCEPTED"),
                appointments(doctorId, "COMPLETED"),
                appointments(doctorId, "CANCELLED"),
                queueRepository.countByDoctorIdAndQueueDateAndStatus(doctorId, today, "WAITING")
                        + queueRepository.countByDoctorIdAndQueueDateAndStatus(doctorId, today, "IN_PROGRESS"));
        response.setLive(Boolean.TRUE.equals(doctor(doctorId).getIsLive()));
        return response;
    }

    public Map<String, Long> getQueueStats(Long doctorId) {
        LocalDate today = LocalDate.now(clock);
        return Map.of(
                "waiting", queueRepository.countByDoctorIdAndQueueDateAndStatus(doctorId, today, "WAITING"),
                "inProgress", queueRepository.countByDoctorIdAndQueueDateAndStatus(doctorId, today, "IN_PROGRESS"),
                "completed", queueRepository.countByDoctorIdAndQueueDateAndStatus(doctorId, today, "DONE"));
    }

    public AnalyticsResponse getAnalytics(Long doctorId) {
        LocalDate today = LocalDate.now(clock);
        return new AnalyticsResponse(
                appointmentRepository.countByDoctorId(doctorId),
                appointments(doctorId, "PENDING"),
                appointments(doctorId, "ACCEPTED"),
                appointments(doctorId, "COMPLETED"),
                appointments(doctorId, "CANCELLED"),
                queueRepository.countByDoctorIdAndQueueDateAndStatus(doctorId, today, "WAITING"),
                queueRepository.countByDoctorIdAndQueueDateAndStatus(doctorId, today, "IN_PROGRESS"),
                queueRepository.countByDoctorIdAndStatus(doctorId, "DONE"),
                queueRepository.countByDoctorId(doctorId));
    }

    private long appointments(Long doctorId, String status) {
        return appointmentRepository.countByDoctorIdAndStatus(doctorId, status);
    }

    private Doctor doctor(Long id) {
        return doctorRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Doctor not found"));
    }

    public DoctorProfileResponse getDoctorProfileByEmail(String email) {

        Doctor doctor = doctorRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Doctor not found with email: " + email));

        DoctorProfileResponse response = new DoctorProfileResponse();

        response.setDoctorId(doctor.getId());
        response.setName(doctor.getName());
        response.setEmail(doctor.getEmail());
        response.setPhoneNumber(doctor.getPhone());
        response.setSpecialization(doctor.getSpecialty());

        response.setQualification(doctor.getQualification());
        response.setExperienceYears(doctor.getExperienceYears());
        response.setConsultationFee(doctor.getConsultationFee());
        response.setClinicName(doctor.getClinicName());
        response.setClinicAddress(doctor.getClinicAddress());
        response.setWorkingHours(doctor.getWorkingHours());
        response.setBio(doctor.getBio());

        return response;
    }

    // ================= UPDATE PROFILE (BY EMAIL) =================
    public DoctorProfileResponse updateDoctorProfileByEmail(
            String email,
            DoctorUpdateRequest request) {

        Doctor doctor = doctorRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Doctor not found"));

        doctor.setName(request.getName());
        doctor.setPhone(request.getPhoneNumber());
        doctor.setSpecialty(request.getSpecialization());

        doctor.setQualification(request.getQualification());
        doctor.setExperienceYears(request.getExperienceYears());
        doctor.setConsultationFee(request.getConsultationFee());

        doctor.setClinicName(request.getClinicName());
        doctor.setClinicAddress(request.getClinicAddress());
        doctor.setWorkingHours(request.getWorkingHours());
        doctor.setBio(request.getBio());

        doctorRepository.save(doctor);

        return getDoctorProfileByEmail(email);
    }
}
