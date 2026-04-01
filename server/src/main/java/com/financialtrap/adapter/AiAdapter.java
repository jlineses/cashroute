package com.financialtrap.adapter;

import com.financialtrap.dto.AiParsedTransaction;
import java.util.List;

public interface AiAdapter {
    List<AiParsedTransaction> parseTransactions(String text, List<byte[]> images);
}
