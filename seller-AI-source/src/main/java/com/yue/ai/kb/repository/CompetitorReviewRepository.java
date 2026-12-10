package com.yue.ai.kb.repository;

import com.yue.ai.kb.domain.CompetitorReviewEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 竞品评论样本仓储。 */
public interface CompetitorReviewRepository extends JpaRepository<CompetitorReviewEntity, Long> {

    /** 高星评论：用于提炼买家认可的卖点。 */
    List<CompetitorReviewEntity> findAllByAsinAndRatingGreaterThanEqualOrderByHelpfulVotesDesc(
            String asin, int rating);

    /** 低星评论：用于提炼痛点和改进方向。 */
    List<CompetitorReviewEntity> findAllByAsinAndRatingLessThanEqualOrderByHelpfulVotesDesc(
            String asin, int rating);
}
