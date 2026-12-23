package sv.timdev.service;

final class TelegramHtml {
    private TelegramHtml() {}
    // Telegram HTML accepts only a small set of named entities. Preserve Unicode as-is.
    static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static String quickViewLink(String url, boolean english) {
        var uri = java.net.URI.create(url);
        if (uri.getHost() == null || uri.getRawUserInfo() != null
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())))
            throw new IllegalArgumentException("Invalid Fuel quick view URL");
        String label = english ? "Open quick view" : "មើលព័ត៌មានលម្អិត";
        return "<a href=\"" + escape(uri.toASCIIString()) + "\">" + label + " ↗</a>";
    }

}
