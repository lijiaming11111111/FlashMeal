package com.school.flashmeal.agent.tools;

import com.school.flashmeal.enums.dish.DishStatus;
import com.school.flashmeal.mapper.DishMapper;
import com.school.flashmeal.vo.dish.DishToolVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 菜品查询工具。
 *
 * 这个类不是 Controller，也不是 Service：
 * 它是“模型可以调用的能力”，方法上的 @Tool 描述会作为工具说明书发给模型。
 * 下单相关的写操作放在 OrderTools，查询和写入分开，职责更清楚。
 */
@Slf4j
@Component
public class DishTools {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 20;

    private final DishMapper dishMapper;

    public DishTools(DishMapper dishMapper) {
        this.dishMapper = dishMapper;
    }

    @Tool(
            name = "search_dishes",
            description = """
                    查询「闪电餐」当前在售的菜品，返回菜品 id、名称、价格、库存、分类、描述。
                    适用场景：用户问有什么吃的、想吃某类口味、问价格或库存、让你推荐菜品。
                    不适用场景：查询订单、修改菜品、下单。
                    参数不确定时传空字符串，不要编造菜名。
                    """
    )
    public List<DishToolVO> searchDishes(
            @ToolParam(
                    description = "菜名、分类或口味关键词，例如：辣、鸡、饮料；没有明确关键词时传空字符串",
                    required = false
            ) String keyword,

            @ToolParam(
                    description = "分类精确名称，例如：主食、饮品；没有明确分类时传空字符串",
                    required = false
            ) String category,

            @ToolParam(
                    description = "最多返回几条，1 到 20，默认 10",
                    required = false
            ) Integer limit) {

        String safeKeyword = normalize(keyword);
        String safeCategory = normalize(category);
        int safeLimit = normalizeLimit(limit);

        List<DishToolVO> dishes = dishMapper.searchOnSaleDishes(
                DishStatus.GROUNDING.getCode(),
                safeKeyword,
                safeCategory,
                safeLimit);

        // 工具日志很重要：排查“模型到底有没有调用工具”时就看这一行
        log.info("工具 search_dishes 调用: keyword={}, category={}, limit={}, 命中={}",
                safeKeyword, safeCategory, safeLimit, dishes.size());

        return dishes;
    }

    @Tool(
            name = "get_dish_detail",
            description = """
                    根据菜品 id 查询单个在售菜品的详细信息：价格、库存、分类、描述。
                    适用场景：用户已经指定了某个菜品或某个菜品 id，想看详情或实时库存。
                    id 必须来自 search_dishes 的返回结果，不要猜测。
                    """
    )
    public DishToolVO getDishDetail(
            @ToolParam(description = "菜品 id，必须来自 search_dishes 的返回结果")
            Integer dishId) {

        if (dishId == null || dishId <= 0) {
            throw new IllegalArgumentException("dishId 必须是正整数");
        }

        DishToolVO dish = dishMapper.getOnSaleDishById(
                dishId, DishStatus.GROUNDING.getCode());

        log.info("工具 get_dish_detail 调用: dishId={}, 命中={}",
                dishId, dish != null);

        // 没找到返回 null，模型会看到 null 并如实告诉用户
        return dish;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private int normalizeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        // 模型给的参数不可信，必须在服务端夹紧范围
        return Math.max(1, Math.min(limit, MAX_LIMIT));
    }
}
