package com.hsbcpulse.cashbook.pro;

/** Travel Guru 会员等级（规则数据）。 */
public class GuruTier {
    public String id = "";
    public String name = "";
    /** 该等级下合资格外币签账的额外回赠率。 */
    public double rate = 0;
    /** 该等级每个会籍年度的额外奖赏上限（奖赏钱）。 */
    public double capAmount = 0;
    /** 升级到该等级所需的累计合资格外币签账（港币等值）。 */
    public double minSpend = 0;
    /** 升级到该等级所需的合资格机票/邮轮/酒店预订次数。 */
    public int minBookings = 0;
}
