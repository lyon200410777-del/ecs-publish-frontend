-- 按北京时间汇总，历史日志不区分草稿和发布，只回填有明确发布日期的文章。
CREATE TABLE post_activity (
    activity_date DATE NOT NULL PRIMARY KEY,
    submissions INT NOT NULL
) ENGINE=InnoDB;

INSERT INTO post_activity (activity_date, submissions)
SELECT CAST(TIMESTAMPADD(HOUR, 8, published_at) AS DATE), COUNT(*)
FROM posts
WHERE status = 'PUBLISHED' AND published_at IS NOT NULL
GROUP BY CAST(TIMESTAMPADD(HOUR, 8, published_at) AS DATE);
