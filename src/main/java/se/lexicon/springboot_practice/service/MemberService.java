package se.lexicon.springboot_practice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.lexicon.springboot_practice.dto.MemberRequest;
import se.lexicon.springboot_practice.dto.MemberResponse;
import se.lexicon.springboot_practice.entity.Member;
import se.lexicon.springboot_practice.exception.ResourceNotFoundException;
import se.lexicon.springboot_practice.repository.BorrowRecordRepository;
import se.lexicon.springboot_practice.repository.MemberRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Service
@RequiredArgsConstructor
@Transactional
public class MemberService {

    private final MemberRepository memberRepository;
    private final BorrowRecordRepository borrowRecordRepository;

    @Transactional(readOnly = true)
    public Page<MemberResponse> getAllMembers(Pageable pageable) {
        return memberRepository.findAll(pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public MemberResponse getMemberById(Long id) {
        return toResponse(findById(id));
    }

    public MemberResponse addMember(MemberRequest request) {
        Member member = Member.builder()
                .name(request.getName())
                .email(request.getEmail())
                .build();
        return toResponse(memberRepository.save(member));
    }

    public MemberResponse updateMember(Long id, MemberRequest request) {
        Member member = memberRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found with id: " + id));
        member.setName(request.getName());
        member.setEmail(request.getEmail());
        return toResponse(member);
    }

    public void deleteMember(Long id) {
        Member member = memberRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found with id: " + id));
        if (borrowRecordRepository.existsByMemberId(id)) {
            throw new IllegalStateException("Cannot delete member '" + member.getName() + "' because they have loan history");
        }
        memberRepository.delete(member);
    }

    private Member findById(Long id) {
        return memberRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found with id: " + id));
    }

    private MemberResponse toResponse(Member member) {
        return MemberResponse.builder()
                .id(member.getId())
                .name(member.getName())
                .email(member.getEmail())
                .build();
    }
}
