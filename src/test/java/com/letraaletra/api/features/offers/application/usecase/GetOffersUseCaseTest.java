package com.letraaletra.api.features.offers.application.usecase;

import com.letraaletra.api.features.offers.application.input.GetOffersInput;
import com.letraaletra.api.features.offers.application.output.GetOffersOutput;
import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.domain.OffersPage;
import com.letraaletra.api.features.offers.domain.repository.OfferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GetOffersUseCaseTest {

    @Mock
    private OfferRepository offerRepository;

    @InjectMocks
    private GetOffersUseCase useCase;

    private GetOffersInput mockInput;
    private OffersPage mockPages;

    @Mock
    private Offer mockOffer1;

    @Mock
    private Offer mockOffer2;

    @BeforeEach
    void setUp() {
        mockInput = mock(GetOffersInput.class);
        mockPages = new OffersPage(mockInput.page(), mockInput.size(), mockInput.sort());
    }

    @Test
    @DisplayName("Should successfully return populated offers page")
    void shouldReturnPopulatedOffersOutputSuccessfully() {

        PageResult<Offer> expectedOffers = new PageResult<>(List.of(mockOffer1, mockOffer2), 2
        , 0, 20, SortSpec.unsorted());

        when(offerRepository.get(mockPages))
                .thenReturn(expectedOffers);

        GetOffersOutput output = useCase.execute(mockInput);

        assertNotNull(output);
        assertEquals(expectedOffers, output.offers());
        assertEquals(2, output.offers().getContent().size());

        verify(offerRepository).get(mockPages);
    }

    @Test
    @DisplayName("Should successfully return empty offers page")
    void shouldReturnEmptyOffersOutputSuccessfully() {

        when(offerRepository.get(mockPages))
                .thenReturn(PageResult.of(List.of(), 0, 0, 20));

        GetOffersOutput output = useCase.execute(mockInput);

        assertNotNull(output);
        assertTrue(output.offers().isEmpty());

        verify(offerRepository).get(mockPages);
    }

    @Test
    @DisplayName("Should propagate repository exceptions")
    void shouldPropagateRepositoryExceptions() {

        when(offerRepository.get(mockPages))
                .thenThrow(new RuntimeException("Database connectivity failure"));

        assertThrows(
                RuntimeException.class,
                () -> useCase.execute(mockInput)
        );
    }
}