package com.krikbuzz.live.config;

import com.krikbuzz.live.model.Match;
import com.krikbuzz.live.model.Role;
import com.krikbuzz.live.model.User;
import com.krikbuzz.live.repository.MatchRepository;
import com.krikbuzz.live.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final MatchRepository matchRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final String adminName;
    private final int demoOvers;

    public DataSeeder(
            UserRepository userRepository,
            MatchRepository matchRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.email:admin@krikbuzz.live}") String adminEmail,
            @Value("${app.admin.password:Admin@12345}") String adminPassword,
            @Value("${app.admin.name:Match Admin}") String adminName,
            @Value("${app.simulator.demo-overs:5}") int demoOvers
    ) {
        this.userRepository = userRepository;
        this.matchRepository = matchRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.adminName = adminName;
        this.demoOvers = demoOvers;
    }

    @Override
    public void run(String... args) {
        seedAdminUser();
        seedDemoMatch();
        seedSecondaryMatch();
    }

    private void seedAdminUser() {
        String email = adminEmail.trim().toLowerCase();
        if (!userRepository.existsByEmail(email)) {
            User admin = new User(email, passwordEncoder.encode(adminPassword), adminName, Role.ADMIN);
            userRepository.save(admin);
            log.info("Seeded admin user: {}", email);
        }
    }

    private void seedDemoMatch() {
        if (!matchRepository.existsById("demo")) {
            Match demo = new Match();
            demo.setId("demo");
            demo.setTitle("India vs Australia");
            demo.setSeries("Krikbuzz T5 Live Showdown");
            demo.setVenue("Wankhede Stadium, Mumbai");
            demo.setTeamA("India");
            demo.setTeamAShort("IND");
            demo.setTeamB("Australia");
            demo.setTeamBShort("AUS");
            demo.setTeamAPlayers(List.of(
                    "Rohit Sharma",
                    "Yashasvi Jaiswal",
                    "Virat Kohli",
                    "Suryakumar Yadav",
                    "Rishabh Pant",
                    "Hardik Pandya",
                    "Ravindra Jadeja",
                    "Jasprit Bumrah"
            ));
            demo.setTeamBPlayers(List.of(
                    "Travis Head",
                    "Mitchell Marsh",
                    "Steve Smith",
                    "Glenn Maxwell",
                    "Josh Inglis",
                    "Marcus Stoinis",
                    "Pat Cummins",
                    "Mitchell Starc"
            ));
            demo.setOversLimit(demoOvers);
            demo.setStatus("LIVE");
            demo.setAutoSimulate(true);
            demo.setCurrentRound(1);
            demo.setCurrentInnings(1);
            demo.setLastSeq(0);
            demo.setRoundStartSeq(0);
            demo.setCreatedAt(Instant.now());
            demo.setUpdatedAt(Instant.now());
            matchRepository.save(demo);
            log.info("Seeded always-live demo match (id=demo, {} overs/innings)", demoOvers);
        }
    }

    private void seedSecondaryMatch() {
        if (!matchRepository.existsById("ipl-classic")) {
            Match m = new Match();
            m.setId("ipl-classic");
            m.setTitle("Mumbai Indians vs Chennai Super Kings");
            m.setSeries("Classic Rivalry Exhibition");
            m.setVenue("M. A. Chidambaram Stadium, Chennai");
            m.setTeamA("Mumbai Indians");
            m.setTeamAShort("MI");
            m.setTeamB("Chennai Super Kings");
            m.setTeamBShort("CSK");
            m.setTeamAPlayers(List.of(
                    "Ishan Kishan",
                    "Rohit Sharma",
                    "Tilak Varma",
                    "Suryakumar Yadav",
                    "Hardik Pandya",
                    "Tim David",
                    "Jasprit Bumrah",
                    "Piyush Chawla"
            ));
            m.setTeamBPlayers(List.of(
                    "Ruturaj Gaikwad",
                    "Devon Conway",
                    "Ajinkya Rahane",
                    "Shivam Dube",
                    "Ravindra Jadeja",
                    "MS Dhoni",
                    "Deepak Chahar",
                    "Matheesha Pathirana"
            ));
            m.setOversLimit(5);
            m.setStatus("UPCOMING");
            m.setAutoSimulate(false);
            m.setCurrentRound(1);
            m.setCurrentInnings(1);
            m.setLastSeq(0);
            m.setRoundStartSeq(0);
            m.setCreatedAt(Instant.now());
            m.setUpdatedAt(Instant.now());
            matchRepository.save(m);
            log.info("Seeded secondary match (id=ipl-classic)");
        }
    }
}
