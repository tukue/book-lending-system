package se.lexicon.springboot_practice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import se.lexicon.springboot_practice.entity.Member;

public interface MemberRepository extends JpaRepository<Member, Long> {
}
