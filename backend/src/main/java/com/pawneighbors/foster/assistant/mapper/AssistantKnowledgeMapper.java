package com.pawneighbors.foster.assistant.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.assistant.dto.AssistantRequests;
import com.pawneighbors.foster.assistant.model.AssistantTypes.Knowledge;
import com.pawneighbors.foster.assistant.model.AssistantTypes.RankedKnowledge;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AssistantKnowledgeMapper {
    String FIELDS = "id, category, question, answer, keywords, enabled, updated_at";

    @Select("SELECT " + FIELDS + " FROM assistant_knowledge WHERE id = #{id}")
    Knowledge find(long id);

    @Select("SELECT " + FIELDS + " FROM assistant_knowledge WHERE id = #{id} FOR UPDATE")
    Knowledge lock(long id);

    @Select("""
            <script>SELECT
            """ + FIELDS + "\n" + """
            FROM assistant_knowledge WHERE 1=1
            <if test="category != null">AND category = #{category}</if>
            <if test="enabled != null">AND enabled = #{enabled}</if>
            ORDER BY updated_at DESC, id DESC</script>
            """)
    IPage<Knowledge> list(
            IPage<Knowledge> page, String category, Boolean enabled);

    String FORMAT_CHARS = "'[[:space:][:punct:]，。！？、：；（）【】《》…]+'";

    @Select("""
            <script>
            WITH input AS (SELECT REGEXP_REPLACE(LOWER(#{message}), """ + FORMAT_CHARS + """
            , '') AS text_value),
            articles AS (
                SELECT id, category, question, answer, keywords, updated_at,
                       REGEXP_REPLACE(LOWER(question), """ + FORMAT_CHARS + """
            , '') AS question_key
                FROM assistant_knowledge WHERE enabled = 1
                <if test="category != null">AND category = #{category}</if>
            ), distinct_terms AS (
                SELECT DISTINCT a.id, REGEXP_REPLACE(LOWER(t.term), """ + FORMAT_CHARS + """
            , '') AS term_key
                FROM articles a
                JOIN JSON_TABLE(
                    CONCAT('[', REPLACE(JSON_QUOTE(REPLACE(COALESCE(a.keywords, ''), '，', ',')), ',', '","'), ']'),
                    '$[*]' COLUMNS (term VARCHAR(512) PATH '$')
                ) t ON TRUE
            ), keyword_points AS (
                SELECT id, SUM(CASE WHEN CHAR_LENGTH(term_key) &gt;= 4 THEN 4 ELSE 2 END) AS points
                FROM distinct_terms CROSS JOIN input
                WHERE CHAR_LENGTH(term_key) &gt;= 2 AND LOCATE(term_key, text_value) &gt; 0
                GROUP BY id
            ), scored AS (
                SELECT a.id, a.category, a.question, a.answer, a.updated_at,
                    CAST(CASE WHEN a.question_key != '' AND LOCATE(a.question_key, text_value) &gt; 0
                         THEN 8 ELSE 0 END + COALESCE(k.points, 0) AS SIGNED) AS score
                FROM articles a CROSS JOIN input LEFT JOIN keyword_points k ON k.id = a.id
            )
            SELECT id, category, question, answer, updated_at, score FROM scored WHERE score &gt; 0
            ORDER BY score DESC, updated_at DESC, id DESC LIMIT 3
            </script>
            """)
    List<RankedKnowledge> search(String message, String category);

    @Insert("""
            INSERT INTO assistant_knowledge (category, question, answer, keywords, enabled, edited_by)
            VALUES (#{item.category}, #{item.question}, #{item.answer}, #{item.keywords}, #{item.enabled}, #{editor})
            """)
    int create(AssistantRequests.Knowledge item, long editor);

    @Update("""
            UPDATE assistant_knowledge SET category = #{item.category}, question = #{item.question}, answer = #{item.answer},
                  keywords = #{item.keywords}, enabled = #{item.enabled}, edited_by = #{editor}
            WHERE id = #{id}
            """)
    int update(long id, AssistantRequests.Knowledge item, long editor);

    @Update("UPDATE assistant_knowledge SET enabled = #{enabled}, edited_by = #{editor} WHERE id = #{id}")
    int setEnabled(long id, boolean enabled, long editor);
}
